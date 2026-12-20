package com.movn.mcode.v1.bots

import com.movn.mcode.core.model.AgentKind
import com.movn.mcode.core.model.Bot
import com.movn.mcode.core.model.BotMemory
import com.movn.mcode.core.model.BotMemorySource
import com.movn.mcode.core.model.ModelSelection
import java.io.File
import java.nio.file.Files
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class BotRepositoryTest {
    private val directory: File = Files.createTempDirectory("mcode-bot-repo-test").toFile()
    private val storeFile = File(directory, "bots.json")

    @After
    fun tearDown() {
        directory.deleteRecursively()
    }

    @Test
    fun createUpdateAndReloadPersistsBotIdentityAndModelSelection() {
        var now = 1_000L
        val repository = BotRepository(storeFile, clock = { now++ }, idGenerator = idSequence("bot-1", "rev-1"))
        val created =
            repository.create(
                name = "  代码审查搭档  ",
                role = "Reviewer",
                tagline = "检查每次提交",
                agent = AgentKind.CODEX,
                modelSelection =
                    ModelSelection(
                        providerId = "openai",
                        modelId = "gpt-5",
                        reasoningEffortId = "high",
                        fastMode = true,
                        agentId = "build",
                    ),
                systemPrompt = "只报告高风险问题",
                workingDirectory = "/workspace/app",
                memoryEnabled = true,
            )

        assertEquals("代码审查搭档", created.name)
        assertEquals(AgentKind.CODEX, created.agent)
        assertEquals("gpt-5", created.modelSelection?.modelId)
        assertEquals("openai", created.modelSelection?.providerId)
        assertTrue(repository.memories.value.getValue(created.id).revisions.isNotEmpty())

        now = 5_000L
        val updated = repository.update(created.copy(name = "安全审查", systemPrompt = "关注权限与注入"))!!
        assertEquals("安全审查", updated.name)
        assertEquals(1_000L, updated.createdAtMillis)
        assertEquals(5_000L, updated.updatedAtMillis)

        val reloaded = BotRepository(storeFile)
        assertEquals(listOf(updated), reloaded.bots.value)
        assertEquals("关注权限与注入", reloaded.bots.value.single().systemPrompt)
    }

    @Test
    fun pinReorderAndDeleteKeepDurableOrdering() {
        val repository = BotRepository(storeFile, idGenerator = idSequence("a", "b", "c", "r1", "r2", "r3"))
        val a = repository.create(name = "A", agent = AgentKind.OPENCODE, workingDirectory = "/a")
        val b = repository.create(name = "B", agent = AgentKind.CODEX, workingDirectory = "/b")
        val c = repository.create(name = "C", agent = AgentKind.ANTIGRAVITY, workingDirectory = "/c")

        assertTrue(repository.reorder(listOf(c.id, a.id, b.id)))
        repository.setPinned(b.id, true)
        assertEquals(listOf(b.id, c.id, a.id), repository.bots.value.map { it.id })

        val reloaded = BotRepository(storeFile)
        assertEquals(listOf(b.id, c.id, a.id), reloaded.bots.value.map { it.id })

        assertTrue(reloaded.delete(c.id))
        assertNull(reloaded.blob(c.id))
        assertEquals(listOf(b.id, a.id), reloaded.bots.value.map { it.id })
    }

    @Test
    fun memoryRevisionsRestoreAndPersistAcrossReload() {
        val repository = BotRepository(storeFile, idGenerator = idSequence("bot", "r1", "r2", "r3", "r4"))
        val bot = repository.create(name = "研究助手", agent = AgentKind.OPENCODE, workingDirectory = "/notes")

        val first = repository.saveMemory(bot.id, "用户偏好 Kotlin")!!
        val firstRevision = first.revisions.last()
        assertEquals(BotMemorySource.USER, firstRevision.source)
        assertEquals("用户偏好 Kotlin", first.content)

        val second = repository.saveMemory(bot.id, "项目使用 Compose", BotMemorySource.AGENT_TIDY)!!
        assertEquals(3, second.revisions.size)
        assertEquals(firstRevision.id, second.revisions.last().parentId)

        val restored = repository.restoreMemoryRevision(bot.id, firstRevision.id)!!
        assertEquals("用户偏好 Kotlin", restored.content)
        assertEquals(BotMemorySource.RESTORED, restored.revisions.last().source)
        assertEquals(firstRevision.id, restored.revisions.last().parentId)

        val reloaded = BotRepository(storeFile)
        val loadedMemory = reloaded.memory(bot.id)!!
        assertEquals("用户偏好 Kotlin", loadedMemory.content)
        assertEquals(4, loadedMemory.revisions.size)
    }

    @Test
    fun conversationLinksRestoreLatestAndFallbackWhenRemoved() {
        var now = 100L
        val repository = BotRepository(storeFile, clock = { now++ }, idGenerator = idSequence("bot"))
        val bot = repository.create(name = "工作伙伴", agent = AgentKind.OPENCODE, workingDirectory = "/work")

        val first = repository.linkConversation(bot.id, "session-1", "local", "/work", "首个会话")!!
        val second = repository.linkConversation(bot.id, "session-2", "local", "/work", "第二个会话", "预览")!!
        assertEquals("session-2", second.conversationId.value)
        assertEquals("session-2", repository.blob(bot.id)!!.lastConversationId?.value)
        assertEquals(2, repository.conversationsFor(bot.id).size)

        // Idempotent re-link keeps one record and updates metadata.
        repository.linkConversation(bot.id, "session-1", "local", "/work", "首个会话", "预览 1")
        assertEquals(2, repository.conversationsFor(bot.id).size)
        assertEquals("session-1", repository.blob(bot.id)!!.lastConversationId?.value)

        assertTrue(repository.removeConversation(bot.id, "session-1"))
        assertEquals("session-2", repository.blob(bot.id)!!.lastConversationId?.value)
        assertNotNull(repository.blob(bot.id)!!.lastConversationTitle)

        val reloaded = BotRepository(storeFile)
        assertEquals("session-2", reloaded.blob(bot.id)!!.lastConversationId?.value)
        assertEquals(1, reloaded.conversations.value.size)
        assertEquals("session-2", reloaded.conversations.value.single().conversationId.value)
        assertEquals("第二个会话", reloaded.conversations.value.single().title)
    }

    @Test
    fun corruptStoreReportsErrorAndPreservesBackupOnNextWrite() {
        storeFile.parentFile?.mkdirs()
        storeFile.writeText("{not-valid-json")
        val repository = BotRepository(storeFile)
        assertTrue(repository.bots.value.isEmpty())
        assertNotNull(repository.loadError.value)
        assertTrue(repository.loadError.value!!.contains("损坏"))

        repository.create(name = "新 Bot", agent = AgentKind.OPENCODE, workingDirectory = "/work")
        val backups = storeFile.parentFile!!.listFiles().orEmpty().filter { it.name.contains(".corrupt-") }
        assertEquals(1, backups.size)
        assertEquals("{not-valid-json", backups.single().readText())
        val reloaded = BotRepository(storeFile)
        assertEquals(1, reloaded.bots.value.size)
    }

    @Test
    fun promptBuilderInjectsIdentityMemoryAndStripsContext() {
        val repository = BotRepository(storeFile, idGenerator = idSequence("bot"))
        val bot = repository.create(name = "交付助手", role = "发布协调", agent = AgentKind.OPENCODE, systemPrompt = "先检查测试再交付", workingDirectory = "/workspace/release")
        val memory = repository.saveMemory(bot.id, "发布前需要更新 CHANGELOG")!!

        val prompt = BotPromptBuilder.composeTaskPrompt(bot, memory, "准备 1.0.0 版本")
        assertTrue(prompt.contains("MCode Bot \"交付助手\""))
        assertTrue(prompt.contains("Role: 发布协调"))
        assertTrue(prompt.contains("先检查测试再交付"))
        assertTrue(prompt.contains("发布前需要更新 CHANGELOG"))
        assertTrue(prompt.endsWith("User task:\n准备 1.0.0 版本"))

        assertEquals("准备 1.0.0 版本", BotPromptBuilder.stripContext(prompt))
        assertEquals("普通消息", BotPromptBuilder.stripContext("普通消息"))

        val memoryDisabled = bot.copy(memoryEnabled = false)
        val promptWithoutMemory = BotPromptBuilder.buildContext(memoryDisabled, memory)
        assertFalse(promptWithoutMemory.contains("发布前需要更新 CHANGELOG"))
    }

    private fun idSequence(vararg ids: String): () -> String {
        val iterator = ids.iterator()
        return { if (iterator.hasNext()) iterator.next() else "generated-${System.nanoTime()}" }
    }
}
