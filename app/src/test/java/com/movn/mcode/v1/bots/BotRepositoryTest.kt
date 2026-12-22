package com.movn.mcode.v1.bots

import com.movn.mcode.core.model.AgentKind
import com.movn.mcode.core.model.Bot
import com.movn.mcode.core.model.BotAvatar
import com.movn.mcode.core.model.BotMemory
import com.movn.mcode.core.model.BotMemorySource
import com.movn.mcode.core.model.ModelSelection
import java.io.File
import java.nio.file.Files
import java.util.Collections
import java.util.concurrent.CountDownLatch
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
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
    fun mascotColorOutfitAvatarPersistsAndLegacyAvatarIdsNormalize() {
        val repository = BotRepository(storeFile, idGenerator = idSequence("mascot-bot"))
        val created =
            repository.create(
                name = "科学家",
                avatar = BotAvatar(iconId = "K2", colorId = "#C9B8E8", outfitId = "scientist"),
                agent = AgentKind.OPENCODE,
                workingDirectory = "/lab",
            )
        assertEquals(BotAvatar(iconId = "K2", colorId = "#c9b8e8", outfitId = "scientist"), created.avatar)

        val updated =
            repository.update(
                created.copy(avatar = BotAvatar(iconId = "T1", colorId = "#1f2126", outfitId = "party")),
            )!!
        val reloaded = BotRepository(storeFile)
        assertEquals(BotAvatar(iconId = "T1", colorId = "#1f2126", outfitId = "party"), reloaded.blob(updated.id)!!.avatar)

        // A file written by an older version with icon/color keys loads as Orca mascot/color values.
        val legacyStore = File(directory, "legacy-bots.json")
        legacyStore.writeText(
            """
            {
              "schemaVersion": 1,
              "bots": [
                {
                  "id": "legacy",
                  "name": "Legacy Bot",
                  "avatarIconId": "book",
                  "avatarColorId": "teal",
                  "agent": "opencode",
                  "workingDirectory": "/legacy"
                }
              ]
            }
            """.trimIndent(),
        )
        val legacyLoaded = BotRepository(legacyStore).blob("legacy")!!
        assertEquals(BotAvatar(iconId = "E1", colorId = "#b5e3d8", outfitId = null), legacyLoaded.avatar)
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

    @Test
    fun concurrentCreatesAndMemoryUpdatesDoNotLoseWrites() {
        val nextId = AtomicInteger()
        val repository = BotRepository(storeFile, idGenerator = { "concurrent-${nextId.incrementAndGet()}" })
        val executor = Executors.newFixedThreadPool(8)
        try {
            val start = CountDownLatch(1)
            val created = Collections.synchronizedList(mutableListOf<Bot>())
            val creates =
                (1..24).map { index ->
                    executor.submit {
                        start.await()
                        created +=
                            repository.create(
                                name = "Bot $index",
                                agent = if (index % 2 == 0) AgentKind.OPENCODE else AgentKind.CODEX,
                                workingDirectory = "/workspace/$index",
                            )
                    }
                }
            start.countDown()
            creates.forEach { it.get(20, TimeUnit.SECONDS) }

            assertEquals(24, repository.bots.value.size)
            assertEquals(24, repository.bots.value.map { it.id }.toSet().size)

            val memoryStart = CountDownLatch(1)
            val memoryWrites =
                created.mapIndexed { index, bot ->
                    executor.submit {
                        memoryStart.await()
                        repository.saveMemory(bot.id, "memory-$index", BotMemorySource.USER)
                    }
                }
            memoryStart.countDown()
            memoryWrites.forEach { it.get(20, TimeUnit.SECONDS) }

            val reloaded = BotRepository(storeFile)
            assertEquals(24, reloaded.bots.value.size)
            created.forEachIndexed { index, bot ->
                assertEquals("memory-$index", reloaded.memory(bot.id)!!.content)
                assertEquals(2, reloaded.memory(bot.id)!!.revisions.size)
            }
        } finally {
            executor.shutdownNow()
        }
    }

    @Test
    fun concurrentSavesForSameBotKeepEveryRevision() {
        val nextId = AtomicInteger()
        val repository = BotRepository(storeFile, idGenerator = { "same-${nextId.incrementAndGet()}" })
        val bot = repository.create(name = "Writer", agent = AgentKind.OPENCODE, workingDirectory = "/work")
        val executor = Executors.newFixedThreadPool(6)
        try {
            val start = CountDownLatch(1)
            val tasks =
                (1..12).map { index ->
                    executor.submit {
                        start.await()
                        repository.saveMemory(bot.id, "note-$index", BotMemorySource.AGENT_TIDY)
                    }
                }
            start.countDown()
            tasks.forEach { it.get(20, TimeUnit.SECONDS) }

            val memory = repository.memory(bot.id)!!
            assertEquals(13, memory.revisions.size)
            assertEquals(13, memory.revisions.map { it.id }.toSet().size)
            assertEquals(memory, BotRepository(storeFile).memory(bot.id))
        } finally {
            executor.shutdownNow()
        }
    }

    @Test
    fun twoRepositoriesSharingAFileMergeTheirWrites() {
        val nextId = AtomicInteger()
        val ids = { "shared-${nextId.incrementAndGet()}" }
        val first = BotRepository(storeFile, idGenerator = ids)
        val second = BotRepository(storeFile, idGenerator = ids)

        val alpha = first.create(name = "Alpha", agent = AgentKind.OPENCODE, workingDirectory = "/a")
        val beta = second.create(name = "Beta", agent = AgentKind.CODEX, workingDirectory = "/b")

        assertEquals(setOf(alpha.id, beta.id), BotRepository(storeFile).bots.value.map { it.id }.toSet())

        val renamed = first.update(alpha.copy(name = "Alpha 2"))!!
        assertEquals("Alpha 2", renamed.name)
        assertEquals(setOf(alpha.id, beta.id), first.bots.value.map { it.id }.toSet())
        assertEquals(setOf(alpha.id, beta.id), BotRepository(storeFile).bots.value.map { it.id }.toSet())
        assertEquals("Alpha 2", BotRepository(storeFile).blob(alpha.id)!!.name)
    }

    @Test
    fun updatePreservesConversationLinkAndRepositoryOwnedFields() {
        val repository =
            BotRepository(storeFile, idGenerator = idSequence("bot", "rev", "conv"))
        val created = repository.create(name = "Stale", agent = AgentKind.OPENCODE, workingDirectory = "/work")
        assertNotNull(repository.linkConversation(created.id, "session-1", "local", "/work", "会话标题"))
        assertTrue(repository.setPinned(created.id, true))
        assertTrue(repository.setArchived(created.id, false))

        // Simulate an editor snapshot taken before the scheduler linked a conversation and before
        // pinning changed.
        val stale =
            created.copy(
                name = "Renamed",
                pinned = false,
                lastConversationId = null,
                lastRuntimeId = null,
                lastConversationTitle = null,
            )
        val updated = repository.update(stale)!!

        assertEquals("Renamed", updated.name)
        assertEquals("session-1", updated.lastConversationId?.value)
        assertEquals("local", updated.lastRuntimeId)
        assertEquals("会话标题", updated.lastConversationTitle)
        assertTrue(updated.pinned)
        assertEquals(created.createdAtMillis, updated.createdAtMillis)
        assertEquals(updated, BotRepository(storeFile).blob(created.id))
    }

    @Test
    fun memoryRestoreAndParentLinksAreIsolatedPerBot() {
        val repository =
            BotRepository(storeFile, idGenerator = idSequence("a", "ar1", "ar2", "ar3", "b", "br1", "br2"))
        val a = repository.create(name = "A", agent = AgentKind.OPENCODE, workingDirectory = "/a")
        val b = repository.create(name = "B", agent = AgentKind.OPENCODE, workingDirectory = "/b")

        val aFirst = repository.saveMemory(a.id, "A first")!!
        val aFirstRevision = aFirst.revisions.last()
        val aSecond = repository.saveMemory(a.id, "A second")!!
        val aSecondRevision = aSecond.revisions.last()

        // A revision id from Bot A cannot be restored onto Bot B.
        assertNull(repository.restoreMemoryRevision(b.id, aFirstRevision.id))

        // A cross-Bot parent id is not linked; the new revision chains to B's own history instead.
        val bMemory = repository.saveMemory(b.id, "B first", parentRevisionId = aSecondRevision.id)!!
        assertEquals(b.id, bMemory.revisions.last().botId)
        assertNotEquals(aSecondRevision.id, bMemory.revisions.last().parentId)
        assertEquals("B first", repository.memory(b.id)!!.content)

        val restored = repository.restoreMemoryRevision(a.id, aFirstRevision.id)!!
        assertEquals("A first", restored.content)
        assertEquals(BotMemorySource.RESTORED, restored.revisions.last().source)
        assertEquals(aFirstRevision.id, restored.revisions.last().parentId)
        assertEquals("A first", repository.memory(a.id)!!.content)
        assertEquals("B first", repository.memory(b.id)!!.content)

        val reloaded = BotRepository(storeFile)
        assertEquals("A first", reloaded.memory(a.id)!!.content)
        assertEquals("B first", reloaded.memory(b.id)!!.content)
        assertEquals(2, reloaded.memory(b.id)!!.revisions.size)
    }

    @Test
    fun deleteCleansMemoryAndConversationsOnlyForDeletedBot() {
        val repository = BotRepository(storeFile, idGenerator = idSequence("a", "ar", "b", "br"))
        val a = repository.create(name = "A", agent = AgentKind.OPENCODE, workingDirectory = "/a")
        val b = repository.create(name = "B", agent = AgentKind.OPENCODE, workingDirectory = "/b")
        repository.saveMemory(a.id, "A memory")
        repository.saveMemory(b.id, "B memory")
        repository.linkConversation(a.id, "session-a", "local", "/a", "A 会话")
        repository.linkConversation(b.id, "session-b", "local", "/b", "B 会话")

        assertTrue(repository.delete(a.id))
        assertNull(repository.blob(a.id))
        assertNull(repository.memory(a.id))
        assertTrue(repository.conversationsFor(a.id).isEmpty())
        assertTrue(repository.bots.value.none { it.id == a.id })

        assertEquals("B memory", repository.memory(b.id)!!.content)
        assertEquals("session-b", repository.conversationsFor(b.id).single().conversationId.value)
        assertEquals("session-b", repository.blob(b.id)!!.lastConversationId?.value)
        assertEquals(setOf("session-a", "session-b"), repository.ownedConversationIds.value)

        val reloaded = BotRepository(storeFile)
        assertEquals(listOf(b.id), reloaded.bots.value.map { it.id })
        assertEquals("B memory", reloaded.memory(b.id)!!.content)
        assertEquals("session-b", reloaded.conversations.value.single().conversationId.value)
        assertEquals(setOf("session-a", "session-b"), reloaded.ownedConversationIds.value)
        assertTrue(reloaded.memories.value.keys.containsAll(listOf(b.id)))
        assertFalse(reloaded.memories.value.containsKey(a.id))
    }

    @Test
    fun removedAndDeletedConversationsStayOwnedAcrossReload() {
        val repository =
            BotRepository(storeFile, idGenerator = idSequence("bot", "rev"))
        val bot = repository.create(name = "A", agent = AgentKind.OPENCODE, workingDirectory = "/a")
        repository.linkConversation(bot.id, "session-1", "local", "/a", "One")
        repository.linkConversation(bot.id, "session-2", "local", "/a", "Two")
        assertTrue(repository.removeConversation(bot.id, "session-1"))
        assertEquals(setOf("session-1", "session-2"), repository.ownedConversationIds.value)
        assertTrue(repository.delete(bot.id))
        assertEquals(setOf("session-1", "session-2"), repository.ownedConversationIds.value)

        val reloaded = BotRepository(storeFile)
        assertTrue(reloaded.bots.value.isEmpty())
        assertTrue(reloaded.conversations.value.isEmpty())
        assertEquals(setOf("session-1", "session-2"), reloaded.ownedConversationIds.value)
    }

    @Test
    fun corruptMainRecoversFromBackupAndQuarantinesDamagedFile() {
        val repository = BotRepository(storeFile, idGenerator = idSequence("bot", "rev"))
        val original = repository.create(name = "Original", agent = AgentKind.OPENCODE, workingDirectory = "/work")
        val backup = File(directory, "bots.json.bak")
        assertTrue(backup.isFile)

        storeFile.writeText("{\"bots\":[{\"id\":\"broken", Charsets.UTF_8)

        val recovered = BotRepository(storeFile)
        assertEquals(listOf(original.id), recovered.bots.value.map { it.id })
        assertNotNull(recovered.loadError.value)
        assertTrue(recovered.loadError.value!!.contains("损坏"))
        assertTrue(recovered.loadError.value!!.contains("备份"))
        assertEquals("Original", recovered.blob(original.id)!!.name)

        val next = recovered.create(name = "Next", agent = AgentKind.CODEX, workingDirectory = "/next")
        assertEquals(2, recovered.bots.value.size)
        assertNull(recovered.loadError.value)
        val quarantined = directory.listFiles().orEmpty().filter { it.name.contains(".corrupt-") }
        assertEquals(1, quarantined.size)
        assertEquals("{\"bots\":[{\"id\":\"broken", quarantined.single().readText())

        val reloaded = BotRepository(storeFile)
        assertEquals(setOf(original.id, next.id), reloaded.bots.value.map { it.id }.toSet())
        assertNull(reloaded.loadError.value)
    }

    @Test
    fun missingMainRecoversFromBackup() {
        val repository = BotRepository(storeFile, idGenerator = idSequence("bot", "rev"))
        val original = repository.create(name = "Original", agent = AgentKind.OPENCODE, workingDirectory = "/work")
        assertTrue(storeFile.delete())

        val recovered = BotRepository(storeFile)
        assertEquals(original.id, recovered.bots.value.single().id)
        assertNotNull(recovered.loadError.value)
        assertTrue(recovered.loadError.value!!.contains("备份"))
    }

    @Test
    fun conversationCannotBeLinkedToAnotherBotOnSameRuntime() {
        val repository =
            BotRepository(storeFile, idGenerator = idSequence("a", "ar", "b", "br"))
        val a = repository.create(name = "A", agent = AgentKind.OPENCODE, workingDirectory = "/a")
        val b = repository.create(name = "B", agent = AgentKind.OPENCODE, workingDirectory = "/b")

        assertNotNull(repository.linkConversation(a.id, "shared-session", "local", "/a", "A 会话"))
        assertNull(repository.linkConversation(b.id, "shared-session", "local", "/b", "B 会话"))
        assertTrue(repository.conversationsFor(b.id).isEmpty())
        assertNull(repository.blob(b.id)!!.lastConversationId)
        assertEquals(a.id, repository.conversationsFor(a.id).single().botId)

        // Same id on a different runtime is a different session and may belong to Bot B.
        assertNotNull(repository.linkConversation(b.id, "shared-session", "remote", "/b", "B 会话"))
        assertEquals("shared-session", repository.blob(b.id)!!.lastConversationId?.value)
        assertEquals(a.id, repository.botIdForConversation("shared-session", "local"))
        assertEquals(b.id, repository.botIdForConversation("shared-session", "remote"))
        assertEquals(null, repository.botIdForConversation("missing"))
    }

    @Test
    fun loadNormalizesDuplicateAndOrphanRecords() {
        directory.mkdirs()
        storeFile.writeText(
            """
            {
              "schemaVersion": 1,
              "bots": [
                {
                  "id": "b1",
                  "name": "First",
                  "workingDirectory": "/a",
                  "lastConversationId": "gone",
                  "lastRuntimeId": "old-runtime",
                  "lastConversationTitle": "Old title"
                },
                {
                  "id": "b1",
                  "name": "Duplicate",
                  "workingDirectory": "/b"
                }
              ],
              "memories": [],
              "conversations": [
                {
                  "botId": "b1",
                  "conversationId": "s1",
                  "title": "Older",
                  "runtimeId": "r1",
                  "workspacePath": "/a",
                  "createdAtMillis": 1,
                  "updatedAtMillis": 5
                },
                {
                  "botId": "b1",
                  "conversationId": "s1",
                  "title": "Newest",
                  "runtimeId": "r1",
                  "workspacePath": "/a",
                  "createdAtMillis": 1,
                  "updatedAtMillis": 10
                },
                {
                  "botId": "missing-bot",
                  "conversationId": "orphan",
                  "title": "Orphan",
                  "runtimeId": "r1",
                  "workspacePath": "/a",
                  "createdAtMillis": 1,
                  "updatedAtMillis": 9
                }
              ]
            }
            """.trimIndent(),
            Charsets.UTF_8,
        )

        val repository = BotRepository(storeFile)
        val bot = repository.bots.value.single()
        assertEquals("First", bot.name)
        assertEquals("s1", bot.lastConversationId?.value)
        assertEquals("Newest", bot.lastConversationTitle)
        assertEquals("r1", bot.lastRuntimeId)
        assertEquals("Newest", repository.conversationsFor(bot.id).single().title)
        assertEquals(setOf("s1", "orphan"), repository.ownedConversationIds.value)
        assertNotNull(repository.memory(bot.id))
        assertTrue(repository.memory(bot.id)!!.content.isEmpty())
    }

    private fun idSequence(vararg ids: String): () -> String {
        val iterator = ids.iterator()
        return { if (iterator.hasNext()) iterator.next() else "generated-${System.nanoTime()}" }
    }
}
