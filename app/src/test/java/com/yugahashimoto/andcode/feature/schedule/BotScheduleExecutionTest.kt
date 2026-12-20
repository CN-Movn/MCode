package com.yugahashimoto.andcode.feature.schedule

import com.movn.mcode.core.model.AgentKind
import com.movn.mcode.core.model.Bot
import com.movn.mcode.core.model.ModelSelection
import com.yugahashimoto.andcode.data.schedule.Schedule
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class BotScheduleExecutionTest {
    private fun candidate(
        id: String,
        agentId: String?,
        connected: Boolean = false,
        unavailable: Boolean = false,
    ) = ScheduleRuntimeCandidate(id = id, agentId = agentId, connected = connected, unavailable = unavailable)

    @Test
    fun `bot schedule resolves only runtimes matching the bot's current agent`() {
        val resolved =
            resolveBotScheduleRuntimeId(
                botAgentId = "codex",
                preferredRuntimeId = "stale-opencode-runtime",
                candidates =
                    listOf(
                        candidate("stale-opencode-runtime", agentId = "opencode", connected = true),
                        candidate("codex-runtime", agentId = "codex", connected = false),
                    ),
            )

        assertEquals("codex-runtime", resolved)
    }

    @Test
    fun `bot schedule never falls back to a stale runtime when its agent has no runtime`() {
        val resolved =
            resolveBotScheduleRuntimeId(
                botAgentId = "codex",
                preferredRuntimeId = "opencode-runtime",
                candidates = listOf(candidate("opencode-runtime", agentId = "opencode", connected = true)),
            )

        assertNull(resolved)
    }

    @Test
    fun `preferred runtime wins only when it matches the agent and is connected`() {
        val candidates =
            listOf(
                candidate("preferred", agentId = "opencode", connected = false),
                candidate("connected", agentId = "opencode", connected = true),
                candidate("other-agent", agentId = "codex", connected = true),
            )

        assertEquals(
            "connected",
            resolveBotScheduleRuntimeId("opencode", "preferred", candidates),
        )
        assertEquals(
            "preferred",
            resolveBotScheduleRuntimeId(
                "opencode",
                "preferred",
                listOf(
                    candidate("preferred", agentId = "opencode", connected = true),
                    candidate("connected", agentId = "opencode", connected = true),
                ),
            ),
        )
    }

    @Test
    fun `disabled runtimes are skipped and all-unavailable yields null`() {
        val unavailableOnly =
            listOf(
                candidate("a", agentId = "opencode", connected = false, unavailable = true),
                candidate("b", agentId = "opencode", connected = true, unavailable = true),
            )
        assertNull(resolveBotScheduleRuntimeId("opencode", "b", unavailableOnly))

        assertEquals(
            "usable",
            resolveBotScheduleRuntimeId(
                "opencode",
                "blocked",
                listOf(
                    candidate("blocked", agentId = "opencode", unavailable = true),
                    candidate("usable", agentId = "opencode"),
                ),
            ),
        )
    }

    @Test
    fun `bot prompt selection uses the bot's live model config instead of stale schedule snapshots`() {
        val bot =
            bot(
                modelSelection =
                    ModelSelection(
                        providerId = "openai",
                        modelId = "gpt-5",
                        reasoningEffortId = "high",
                        agentId = "plan",
                    ),
            )
        val staleSchedule =
            Schedule(
                runtimeId = "r",
                providerId = "anthropic",
                modelId = "claude",
                agentId = "build",
                prompt = "run",
            )

        val selection = botSchedulePromptSelection(bot, staleSchedule)
        assertEquals("openai", selection.providerId)
        assertEquals("gpt-5", selection.modelId)
        assertEquals("high", selection.variant)
        assertEquals("plan", selection.agentId)

        val followingDefault = botSchedulePromptSelection(bot.copy(modelSelection = null), staleSchedule)
        assertNull(followingDefault.providerId)
        assertNull(followingDefault.modelId)
        assertNull(followingDefault.agentId)
        assertNull(followingDefault.variant)

        val plain = botSchedulePromptSelection(null, staleSchedule)
        assertEquals("anthropic", plain.providerId)
        assertEquals("claude", plain.modelId)
        assertEquals("build", plain.agentId)
        assertNull(plain.variant)
    }

    @Test
    fun `workspace follows the bot's live directory and falls back for plain schedules`() {
        val bot = bot(workingDirectory = "/live/project")
        val schedule = Schedule(runtimeId = "r", workspacePath = "/old/project", prompt = "run")

        assertEquals("/live/project", botScheduleWorkspace(bot, schedule))
        assertEquals("/old/project", botScheduleWorkspace(null, schedule))
        assertEquals(
            "/old/project",
            botScheduleWorkspace(bot.copy(workingDirectory = "  "), schedule),
        )
        assertNull(botScheduleWorkspace(null, schedule.copy(workspacePath = " ")))
    }

    @Test
    fun `notification title includes bot and schedule names`() {
        assertEquals("巡检助手 · 每日检查", botScheduleNotificationTitle("巡检助手", "每日检查"))
        assertEquals("巡检助手", botScheduleNotificationTitle("巡检助手", " "))
        assertEquals("每日检查", botScheduleNotificationTitle(null, "每日检查"))
        assertEquals("", botScheduleNotificationTitle(" ", " "))
        assertEquals("巡检助手 · 每日检查 · 正在运行", botScheduleForegroundText("巡检助手 · 每日检查", "正在运行"))
        assertEquals("正在运行", botScheduleForegroundText("", "正在运行"))
    }

    private fun bot(
        id: String = "bot",
        workingDirectory: String = "/workspace",
        modelSelection: ModelSelection? = null,
    ) = Bot(
        id = id,
        name = "巡检助手",
        agent = AgentKind.OPENCODE,
        modelSelection = modelSelection,
        workingDirectory = workingDirectory,
        createdAtMillis = 1L,
        updatedAtMillis = 1L,
    )
}
