package com.movn.mcode.v1.bots.group

import com.movn.mcode.core.model.AgentKind
import com.movn.mcode.core.model.Bot
import com.movn.mcode.core.model.BotGroupMessage
import com.movn.mcode.core.model.BotGroupMessageRole
import com.movn.mcode.core.model.BotGroupMessageStatus
import com.movn.mcode.core.model.BotGroupTurnRole
import com.movn.mcode.core.model.BotMemory
import com.movn.mcode.core.model.ModelSelection
import com.yugahashimoto.andcode.core.api.OpenCodeModel
import com.yugahashimoto.andcode.core.api.OpenCodeProvider
import com.yugahashimoto.andcode.core.api.ProviderCatalog
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class BotGroupRuntimeResolverTest {
    private fun candidate(
        id: String,
        agentId: String?,
        connected: Boolean = false,
        remoteOpenCode: Boolean = false,
        unavailable: Boolean = false,
    ) = BotGroupRuntimeCandidate(
        id = id,
        agentId = agentId,
        remoteOpenCode = remoteOpenCode,
        connected = connected,
        unavailable = unavailable,
    )

    @Test
    fun `bot agent resolves only matching runtime and never falls back to another agent`() {
        val resolved =
            resolveBotGroupRuntimeId(
                botAgentId = AgentKind.CODEX.id,
                candidates =
                    listOf(
                        candidate("opencode-connected", agentId = AgentKind.OPENCODE.id, connected = true),
                        candidate("codex-disconnected", agentId = AgentKind.CODEX.id, connected = false),
                    ),
            )
        assertEquals("codex-disconnected", resolved)

        assertNull(
            resolveBotGroupRuntimeId(
                botAgentId = AgentKind.CODEX.id,
                candidates = listOf(candidate("opencode-connected", agentId = AgentKind.OPENCODE.id, connected = true)),
            ),
        )
    }

    @Test
    fun `prefers connected matching runtime and skips unavailable candidates`() {
        val resolved =
            resolveBotGroupRuntimeId(
                botAgentId = AgentKind.OPENCODE.id,
                candidates =
                    listOf(
                        candidate("unavailable", agentId = AgentKind.OPENCODE.id, connected = true, unavailable = true),
                        candidate("idle", agentId = AgentKind.OPENCODE.id, connected = false),
                        candidate("connected", agentId = AgentKind.OPENCODE.id, connected = true),
                    ),
            )
        assertEquals("connected", resolved)

        assertNull(
            resolveBotGroupRuntimeId(
                botAgentId = AgentKind.OPENCODE.id,
                candidates =
                    listOf(
                        candidate("a", agentId = AgentKind.OPENCODE.id, connected = true, unavailable = true),
                        candidate("b", agentId = AgentKind.OPENCODE.id, unavailable = true),
                    ),
            ),
        )
    }

    @Test
    fun `remote target with no local agent is eligible only for OpenCode`() {
        val remotes =
            listOf(
                candidate("remote", agentId = null, remoteOpenCode = true, connected = true),
            )
        assertEquals("remote", resolveBotGroupRuntimeId(AgentKind.OPENCODE.id, remotes))
        assertNull(resolveBotGroupRuntimeId(AgentKind.CODEX.id, remotes))
        assertNull(resolveBotGroupRuntimeId(AgentKind.ANTIGRAVITY.id, remotes))

        val unknownLocal = listOf(candidate("unknown", agentId = null, remoteOpenCode = false, connected = true))
        assertNull(resolveBotGroupRuntimeId(AgentKind.OPENCODE.id, unknownLocal))
    }

    @Test
    fun `default-model bot follows preferred connected provider model and agent`() {
        val catalog =
            ProviderCatalog(
                all =
                    listOf(
                        OpenCodeProvider(
                            id = "opencode-go",
                            models =
                                mapOf(
                                    "old-model" to OpenCodeModel(id = "old-model", status = "deprecated"),
                                    "glm-5" to OpenCodeModel(id = "glm-5"),
                                    "kimi-k2" to OpenCodeModel(id = "kimi-k2"),
                                ),
                        ),
                        OpenCodeProvider(
                            id = "disconnected",
                            models = mapOf("m1" to OpenCodeModel(id = "m1")),
                        ),
                    ),
                connected = listOf("opencode-go"),
            )

        val resolved =
            resolveBotGroupModelSelection(
                selection = null,
                preferred = BotGroupDefaultModelSelection(providerId = "opencode-go", modelId = "glm-5", agentId = "build"),
                providers = catalog,
            )

        assertEquals("opencode-go", resolved.providerId)
        assertEquals("glm-5", resolved.modelId)
        assertEquals("build", resolved.agentId)
    }

    @Test
    fun `default-model bot falls back to first usable model when preferred is unavailable`() {
        val catalog =
            ProviderCatalog(
                all =
                    listOf(
                        OpenCodeProvider(
                            id = "openai",
                            models =
                                mapOf(
                                    "deprecated" to OpenCodeModel(id = "deprecated", status = "deprecated"),
                                    "gpt-5" to OpenCodeModel(id = "gpt-5"),
                                    "gpt-6" to OpenCodeModel(id = "gpt-6"),
                                ),
                        ),
                    ),
                connected = listOf("openai"),
            )

        val resolved =
            resolveBotGroupModelSelection(
                selection = null,
                preferred = BotGroupDefaultModelSelection(providerId = "missing-provider", modelId = "missing-model"),
                providers = catalog,
            )

        assertEquals("openai", resolved.providerId)
        assertEquals("gpt-5", resolved.modelId)
        assertNull(resolved.agentId)
    }

    @Test
    fun `explicit bot model selection is kept unchanged`() {
        val resolved =
            resolveBotGroupModelSelection(
                selection = ModelSelection(providerId = "openai", modelId = "gpt-5", agentId = "plan"),
                preferred = BotGroupDefaultModelSelection(providerId = "opencode-go", modelId = "glm-5"),
                providers = ProviderCatalog(),
            )

        assertEquals("openai", resolved.providerId)
        assertEquals("gpt-5", resolved.modelId)
        assertEquals("plan", resolved.agentId)
    }
}

class BotGroupPromptComposerTest {
    private fun bot(
        id: String = "bot-a",
        name: String = "Alpha",
        systemPrompt: String = "ALPHA_PROMPT",
        role: String = "Reviewer",
        directory: String = "/workspace/a",
    ) = Bot(
        id = id,
        name = name,
        role = role,
        agent = AgentKind.OPENCODE,
        modelSelection = com.movn.mcode.core.model.ModelSelection(providerId = "openai", modelId = "gpt-5"),
        systemPrompt = systemPrompt,
        workingDirectory = directory,
        createdAtMillis = 1L,
        updatedAtMillis = 1L,
    )

    private fun message(
        id: String,
        role: BotGroupMessageRole,
        text: String,
        status: BotGroupMessageStatus = BotGroupMessageStatus.COMPLETED,
        senderName: String? = null,
        senderAgent: String? = null,
        senderModel: String? = null,
        senderBotId: String? = null,
    ) = BotGroupMessage(
        id = id,
        groupId = "g1",
        taskId = "t1",
        timestampMillis = 10L,
        role = role,
        status = status,
        senderBotId = senderBotId,
        senderName = senderName,
        senderAgent = senderAgent,
        senderModel = senderModel,
        text = text,
    )

    @Test
    fun `group context is attributed and bounded below the bot prompt limit`() {
        val messages =
            buildList {
                add(message("u1", BotGroupMessageRole.USER, "please review"))
                add(
                    message(
                        id = "b1",
                        role = BotGroupMessageRole.BOT,
                        text = "confirmed",
                        senderBotId = "bot-a",
                        senderName = "Alpha",
                        senderAgent = "OpenCode",
                        senderModel = "openai/gpt-5",
                    ),
                )
                add(message("b2", BotGroupMessageRole.BOT, "", status = BotGroupMessageStatus.RUNNING))
                repeat(80) { index ->
                    add(message("b-extra-$index", BotGroupMessageRole.BOT, "long reply ".repeat(40) + index, senderName = "Beta"))
                }
            }
        val context = BotGroupPromptComposer.buildGroupContext("Squad", messages)
        assertTrue(context.length <= BotGroupPromptComposer.MAX_GROUP_CONTEXT_CHARS)
        assertTrue(context.contains("context only"))
        assertTrue(context.contains("never copy it into long-term memory"))
        assertTrue(context.contains("earlier message(s) omitted"))

        val shortContext = BotGroupPromptComposer.buildGroupContext("Squad", messages.take(3))
        assertTrue(shortContext.contains("[User]: please review"))
        assertTrue(shortContext.contains("[Bot Alpha (OpenCode · openai/gpt-5)]: confirmed"))
        assertFalse(shortContext.contains("RUNNING"))

        val prompt =
            BotGroupPromptComposer.composeTurnPrompt(
                bot = bot(),
                memory = BotMemory(botId = "bot-b", content = "OTHER_BOT_SECRET", updatedAtMillis = 1L),
                groupName = "Squad",
                messages = messages.take(2),
                taskText = "please review",
                memberNames =
                    mapOf(
                        "bot-a" to "Alpha",
                        "bot-b" to "Beta",
                        "bot-c" to "代码审查",
                        "bot-d" to "项目开发",
                    ),
            )
        assertTrue(prompt.contains("ALPHA_PROMPT"))
        assertTrue(prompt.contains("Role: Reviewer"))
        assertFalse(prompt.contains("OTHER_BOT_SECRET"))
        assertTrue(prompt.contains("[User]: please review"))
        assertTrue(prompt.contains("Group members (exact @names)"))
        assertTrue(prompt.contains("@Alpha (you)"))
        assertTrue(prompt.contains("@项目开发"))
        assertTrue(prompt.contains("for example @Beta"))

        val withOwnMemory =
            BotGroupPromptComposer.composeTurnPrompt(
                bot = bot(),
                memory = BotMemory(botId = "bot-a", content = "OWN_SECRET", updatedAtMillis = 1L),
                groupName = "Squad",
                messages = messages.take(2),
                taskText = "please review",
            )
        assertTrue(withOwnMemory.contains("OWN_SECRET"))
    }

    @Test
    fun `follow up prompt explains trigger and original request without leaking other memory`() {
        val prompt =
            BotGroupPromptComposer.composeTurnPrompt(
                bot = bot(id = "bot-b", name = "Beta", systemPrompt = "BETA_PROMPT"),
                memory = BotMemory(botId = "bot-b", content = "BETA_SECRET", updatedAtMillis = 1L),
                groupName = "Squad",
                messages =
                    listOf(
                        message("u1", BotGroupMessageRole.USER, "ship it"),
                        message(
                            "b1",
                            BotGroupMessageRole.BOT,
                            "Beta please verify @Beta",
                            senderBotId = "bot-a",
                            senderName = "Alpha",
                            senderAgent = "OpenCode",
                            senderModel = "openai/gpt-5",
                        ),
                    ),
                taskText = "ship it",
                isFollowUp = true,
                round = 1,
                triggerBotName = "Alpha",
                triggerText = "Beta please verify @Beta",
                originalUserText = "ship it",
                memberNames = mapOf("bot-a" to "Alpha", "bot-b" to "Beta"),
            )
        assertTrue(prompt.contains("BETA_PROMPT"))
        assertTrue(prompt.contains("BETA_SECRET"))
        assertTrue(prompt.contains("mentioned you in their group reply"))
        assertTrue(prompt.contains("Triggering reply from Alpha"))
        assertTrue(prompt.contains("ship it"))
        assertTrue(prompt.contains("@Alpha、@Beta (you)"))
        assertTrue(prompt.contains("for example @Alpha"))
        assertFalse(prompt.contains("@Beta please verify @Beta"))
    }

    @Test
    fun `coordinator and worker prompts explain dispatch loop and reports`() {
        val memberNames = mapOf("bot-a" to "Lead", "bot-b" to "Beta")
        val plan =
            BotGroupPromptComposer.composeTurnPrompt(
                bot = bot(id = "bot-a", name = "Lead", systemPrompt = "LEAD_PROMPT"),
                memory = null,
                groupName = "Squad",
                messages = listOf(message("u1", BotGroupMessageRole.USER, "ship the feature")),
                taskText = "ship the feature",
                memberNames = memberNames,
                turnRole = BotGroupTurnRole.COORDINATOR_PLAN,
                coordinatorBotId = "bot-a",
            )
        assertTrue(plan.contains("LEAD_PROMPT"))
        assertTrue(plan.contains("coordinator (总管)"))
        assertTrue(plan.contains("@Lead (you, coordinator)"))
        assertTrue(plan.contains("@Beta"))
        assertTrue(plan.contains("do not include any @member mention"))
        assertTrue(plan.contains("ship the feature"))

        val review =
            BotGroupPromptComposer.composeTurnPrompt(
                bot = bot(id = "bot-a", name = "Lead", systemPrompt = "LEAD_PROMPT"),
                memory = null,
                groupName = "Squad",
                messages = listOf(message("u1", BotGroupMessageRole.USER, "ship the feature")),
                taskText = "ship the feature",
                originalUserText = "ship the feature",
                memberNames = memberNames,
                turnRole = BotGroupTurnRole.COORDINATOR_REVIEW,
                coordinatorBotId = "bot-a",
                round = 1,
                workerReportsText = "Worker @Beta — COMPLETED:\nImplemented and tested",
            )
        assertTrue(review.contains("Worker @Beta — COMPLETED"))
        assertTrue(review.contains("Implemented and tested"))
        assertTrue(review.contains("Review the worker reports"))

        val worker =
            BotGroupPromptComposer.composeTurnPrompt(
                bot = bot(id = "bot-b", name = "Beta", systemPrompt = "BETA_PROMPT"),
                memory = null,
                groupName = "Squad",
                messages = listOf(message("u1", BotGroupMessageRole.USER, "ship the feature")),
                taskText = "ship the feature",
                originalUserText = "ship the feature",
                isFollowUp = true,
                round = 1,
                triggerBotName = "Lead",
                triggerText = "Please @Beta implement the login page",
                memberNames = memberNames,
                turnRole = BotGroupTurnRole.WORKER,
                coordinatorBotId = "bot-a",
            )
        assertTrue(worker.contains("BETA_PROMPT"))
        assertTrue(worker.contains("worker Bot"))
        assertTrue(worker.contains("coordinator Lead"))
        assertTrue(worker.contains("Do not @mention any group member"))
        assertTrue(worker.contains("ship the feature"))
        assertTrue(worker.contains("Please @Beta implement the login page"))
    }
}
