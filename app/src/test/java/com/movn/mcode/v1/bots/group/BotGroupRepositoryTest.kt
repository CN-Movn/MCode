package com.movn.mcode.v1.bots.group

import com.movn.mcode.core.model.BotGroupExecutionMode
import com.movn.mcode.core.model.BotGroupMessageRole
import com.movn.mcode.core.model.BotGroupMessageStatus
import com.movn.mcode.core.model.BotGroupOrchestration
import com.movn.mcode.core.model.BotGroupTurnRole
import com.movn.mcode.core.model.resolvedCoordinatorBotId
import java.io.File
import java.nio.file.Files
import java.util.concurrent.atomic.AtomicInteger
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class BotGroupRepositoryTest {
    private val directory: File = Files.createTempDirectory("mcode-bot-group-repo-test").toFile()
    private val storeFile = File(directory, "bots/groups.json")
    private val knownBots = mutableSetOf("bot-a", "bot-b", "bot-c")

    @After
    fun tearDown() {
        directory.deleteRecursively()
    }

    private fun repository(
        clock: () -> Long = { 1_000L },
        ids: () -> String = idSequence("g1", "g2", "g3", "m1", "m2", "m3", "m4", "m5", "m6"),
        maxMessages: Int = BotGroupRepository.MAX_MESSAGES_PER_GROUP,
    ): BotGroupRepository =
        BotGroupRepository(
            storeFile = storeFile,
            clock = clock,
            idGenerator = ids,
            botExists = { it in knownBots },
            maxMessagesPerGroup = maxMessages,
        )

    @Test
    fun `create update rename members orchestration persist across reload`() {
        var now = 100L
        val repo = repository(clock = { now++ }, ids = idSequence("g1", "g2", "m1"))
        val created =
            repo.createGroup(
                name = "  Review Squad  ",
                memberBotIds = listOf("bot-a", "bot-b", "bot-c"),
                orchestration =
                    BotGroupOrchestration(
                        mode = BotGroupExecutionMode.PARALLEL,
                        coordinatorBotId = "bot-b",
                        turnTimeoutMillis = 45_000L,
                    ),
            )
        assertEquals("g1", created.id)
        assertEquals("Review Squad", created.name)
        assertEquals(listOf("bot-a", "bot-b", "bot-c"), created.memberBotIds)
        assertEquals(BotGroupExecutionMode.PARALLEL, created.orchestration.mode)
        assertEquals("bot-b", created.orchestration.coordinatorBotId)
        assertEquals(45_000L, created.orchestration.turnTimeoutMillis)

        assertNotNull(repo.saveMemberSession("g1", "bot-a", "runtime-1", "session-a", "/workspace/a", "A"))
        assertNotNull(repo.saveMemberSession("g1", "bot-c", "runtime-2", "session-c", "/workspace/c", "C"))
        assertEquals(
            setOf("session-a", "session-c"),
            repo.memberSessions.value.map { it.sessionId }.toSet(),
        )

        val renamed = repo.renameGroup("g1", "Review Crew")!!
        assertEquals("Review Crew", renamed.name)
        assertEquals(created.createdAtMillis, renamed.createdAtMillis)
        assertTrue(renamed.updatedAtMillis >= created.updatedAtMillis)

        val membersUpdated = repo.updateMembers("g1", listOf("bot-a", "bot-b"))!!
        assertEquals(listOf("bot-a", "bot-b"), membersUpdated.memberBotIds)
        assertNotNull(repo.memberSession("g1", "bot-a"))
        assertNull(repo.memberSession("g1", "bot-c"))

        val orchestrationUpdated =
            repo.updateOrchestration(
                "g1",
                BotGroupOrchestration(
                    mode = BotGroupExecutionMode.SEQUENTIAL,
                    coordinatorBotId = "bot-b",
                    turnTimeoutMillis = 10L,
                ),
            )!!
        assertEquals("bot-b", orchestrationUpdated.orchestration.coordinatorBotId)
        assertEquals(BotGroupOrchestration.MIN_TURN_TIMEOUT_MILLIS, orchestrationUpdated.orchestration.turnTimeoutMillis)

        val reloaded = repository(clock = { now++ })
        val loaded = reloaded.group("g1")!!
        assertEquals("Review Crew", loaded.name)
        assertEquals(listOf("bot-a", "bot-b"), loaded.memberBotIds)
        assertEquals(BotGroupExecutionMode.SEQUENTIAL, loaded.orchestration.mode)
        assertEquals("bot-b", loaded.orchestration.coordinatorBotId)
        assertEquals("session-a", reloaded.memberSession("g1", "bot-a")!!.sessionId)
        assertEquals(listOf("session-a"), reloaded.memberSessions.value.map { it.sessionId })
    }

    @Test
    fun `pin and archive persist and sort pinned active groups ahead of archived groups`() {
        var now = 100L
        val repo = repository(clock = { now++ }, ids = idSequence("g1", "g2", "g3"))
        val alpha = repo.createGroup("Alpha", listOf("bot-a", "bot-b"))
        val beta = repo.createGroup("Beta", listOf("bot-a", "bot-b"))
        val gamma = repo.createGroup("Gamma", listOf("bot-a", "bot-b"))

        assertTrue(repo.setPinned(gamma.id, true))
        assertTrue(repo.setArchived(alpha.id, true))

        val reloaded = repository(clock = { now++ })
        assertEquals(listOf("Gamma", "Beta", "Alpha"), reloaded.groups.value.map { it.name })
        assertTrue(reloaded.group(gamma.id)!!.pinned)
        assertFalse(reloaded.group(gamma.id)!!.archived)
        assertTrue(reloaded.group(alpha.id)!!.archived)
        assertFalse(reloaded.group(beta.id)!!.pinned)
        assertFalse(reloaded.setPinned("missing-group", true))
        assertFalse(reloaded.setArchived("missing-group", true))
    }

    @Test
    fun `validation rejects missing members duplicates and missing bots`() {
        val repo = repository()
        assertThrows(IllegalArgumentException::class.java) {
            repo.createGroup("Solo", listOf("bot-a"))
        }
        assertThrows(IllegalArgumentException::class.java) {
            repo.createGroup("Dup", listOf("bot-a", "bot-a"))
        }
        assertThrows(IllegalArgumentException::class.java) {
            repo.createGroup("Ghost", listOf("bot-a", "ghost"))
        }
        assertThrows(IllegalArgumentException::class.java) {
            repo.createGroup("   ", listOf("bot-a", "bot-b"))
        }
        assertThrows(IllegalArgumentException::class.java) {
            repo.createGroup("Too many", (1..17).map { "bot-$it" })
        }
        assertTrue(repo.groups.value.isEmpty())
    }

    @Test
    fun `messages and member sessions persist and delete group cleans visible data but keeps owned ids`() {
        var now = 10L
        val repo = repository(clock = { now++ })
        val group = repo.createGroup("Team", listOf("bot-a", "bot-b"))
        val user =
            repo.appendMessage(
                groupId = group.id,
                taskId = "task-1",
                role = BotGroupMessageRole.USER,
                status = BotGroupMessageStatus.COMPLETED,
                text = "  @bot-a hello  ",
                mentions = listOf("bot-a", "bot-a"),
                broadcast = false,
            )!!
        val bot =
            repo.appendMessage(
                groupId = group.id,
                taskId = "task-1",
                role = BotGroupMessageRole.BOT,
                status = BotGroupMessageStatus.COMPLETED,
                text = "done",
                senderBotId = "bot-a",
                senderName = "Alpha",
                senderRole = "Reviewer",
                senderAgent = "OpenCode",
                senderModel = "openai/gpt-5",
                round = 1,
                replyToMessageId = user.id,
                replyToBotId = "bot-b",
                toolSummary = listOf(com.movn.mcode.core.model.BotGroupToolSummary("bash", "completed", "tests")),
                attachments = listOf(com.movn.mcode.core.model.BotGroupAttachment("a.txt", "text/plain", "/workspace/a")),
            )!!
        repo.appendMessage(
            groupId = group.id,
            taskId = "task-1",
            role = BotGroupMessageRole.BOT,
            status = BotGroupMessageStatus.COMPLETED,
            text = "older turn",
            senderBotId = "bot-b",
            senderName = "Beta",
            sessionId = "historical-session",
            runtimeId = "local",
        )
        repo.saveMemberSession(group.id, "bot-a", "local", "session-1", "/workspace/a", "A")
        assertTrue("historical-session" in repo.ownedSessionIds.value)
        assertTrue("session-1" in repo.ownedSessionIds.value)

        val reloaded = repository(clock = { now++ })
        val messages = reloaded.messagesFor(group.id)
        assertEquals(3, messages.size)
        assertEquals(user.id, messages[0].id)
        assertEquals(listOf("bot-a"), messages[0].mentions)
        assertEquals(bot.id, messages[1].id)
        assertEquals("Alpha", messages[1].senderName)
        assertEquals("openai/gpt-5", messages[1].senderModel)
        assertEquals(listOf("bash"), messages[1].toolSummary.map { it.name })
        assertEquals("session-1", reloaded.memberSession(group.id, "bot-a")!!.sessionId)
        assertEquals(setOf("session-1", "historical-session"), reloaded.ownedSessionIds.value)

        assertTrue(reloaded.deleteGroup(group.id))
        assertNull(reloaded.group(group.id))
        assertTrue(reloaded.messagesFor(group.id).isEmpty())
        assertNull(reloaded.memberSession(group.id, "bot-a"))
        assertEquals(setOf("session-1", "historical-session"), reloaded.ownedSessionIds.value)
        val afterDelete = repository()
        assertNull(afterDelete.group(group.id))
        assertTrue(afterDelete.messages.value.isEmpty())
        assertEquals(setOf("session-1", "historical-session"), afterDelete.ownedSessionIds.value)
    }

    @Test
    fun `owned session ids survive message pruning and member session remaps`() {
        val repo = repository(ids = idSequence("g1", "m1", "m2", "m3"), maxMessages = 2)
        val group = repo.createGroup("Prune", listOf("bot-a", "bot-b"))
        repo.appendMessage(
            groupId = group.id,
            taskId = "t1",
            role = BotGroupMessageRole.BOT,
            text = "old",
            senderBotId = "bot-a",
            sessionId = "old-session",
        )
        repo.appendMessage(group.id, "t2", BotGroupMessageRole.USER, text = "u1")
        repo.appendMessage(group.id, "t2", BotGroupMessageRole.USER, text = "u2")
        assertTrue(repo.messagesFor(group.id).none { it.sessionId == "old-session" })
        repo.saveMemberSession(group.id, "bot-a", "local", "new-session")
        repo.saveMemberSession(group.id, "bot-a", "local", "latest-session")
        assertEquals(
            setOf("old-session", "new-session", "latest-session"),
            repository().ownedSessionIds.value,
        )
    }

    @Test
    fun `corrupt main recovers from backup and quarantines damaged file on next write`() {
        val repo = repository(ids = idSequence("g1", "m1"))
        val group = repo.createGroup("Backup Team", listOf("bot-a", "bot-b"))
        repo.appendMessage(group.id, "task", BotGroupMessageRole.USER, text = "keep me")
        val backup = File(directory, "bots/groups.json.bak")
        assertTrue(backup.isFile)

        storeFile.writeText("{\"groups\":[{\"id\":\"broken", Charsets.UTF_8)
        val recovered = repository(ids = idSequence("g2", "m2"))
        assertEquals(listOf(group.id), recovered.groups.value.map { it.id })
        assertEquals("Backup Team", recovered.group(group.id)!!.name)
        assertEquals("keep me", recovered.messagesFor(group.id).single().text)
        assertNotNull(recovered.loadError.value)
        assertTrue(recovered.loadError.value!!.contains("损坏"))
        assertTrue(recovered.loadError.value!!.contains("备份"))

        recovered.appendMessage(group.id, "task", BotGroupMessageRole.SYSTEM, text = "after recovery")
        assertNull(recovered.loadError.value)
        val quarantined = File(directory, "bots").listFiles().orEmpty().filter { it.name.contains(".corrupt-") }
        assertEquals(1, quarantined.size)
        assertEquals("{\"groups\":[{\"id\":\"broken", quarantined.single().readText())
        val reloaded = repository()
        assertEquals(2, reloaded.messagesFor(group.id).size)
        assertNull(reloaded.loadError.value)
    }

    @Test
    fun `missing main recovers from backup and corrupt without backup starts empty then quarantines`() {
        val repo = repository(ids = idSequence("g1"))
        val group = repo.createGroup("Original", listOf("bot-a", "bot-b"))
        assertTrue(storeFile.delete())
        val recovered = repository()
        assertEquals(group.id, recovered.groups.value.single().id)
        assertNotNull(recovered.loadError.value)
        assertTrue(recovered.loadError.value!!.contains("备份"))

        storeFile.writeText("not-json", Charsets.UTF_8)
        File(directory, "bots/groups.json.bak").delete()
        val broken = repository(ids = idSequence("g2"))
        assertTrue(broken.groups.value.isEmpty())
        assertTrue(broken.loadError.value!!.contains("损坏"))
        broken.createGroup("Fresh", listOf("bot-a", "bot-b"))
        val quarantined = File(directory, "bots").listFiles().orEmpty().filter { it.name.contains(".corrupt-") }
        assertEquals(1, quarantined.size)
        assertEquals("not-json", quarantined.single().readText())
        assertNull(broken.loadError.value)
        assertEquals(1, repository().groups.value.size)
    }

    @Test
    fun `restart recovers orphaned queued running and pending tasks honestly`() {
        val repo = repository(ids = idSequence("g1", "m1", "m2", "m3", "m4"))
        val group = repo.createGroup("Interrupted", listOf("bot-a", "bot-b"))
        val done = repo.appendMessage(group.id, "t1", BotGroupMessageRole.BOT, BotGroupMessageStatus.COMPLETED, text = "ok", senderBotId = "bot-a")!!
        val running = repo.appendMessage(group.id, "t1", BotGroupMessageRole.BOT, BotGroupMessageStatus.RUNNING, text = "partial", senderBotId = "bot-b")!!
        val queued = repo.appendMessage(group.id, "t2", BotGroupMessageRole.BOT, BotGroupMessageStatus.QUEUED, senderBotId = "bot-a")!!
        val pending = repo.appendMessage(group.id, "t3", BotGroupMessageRole.BOT, BotGroupMessageStatus.PENDING_APPROVAL, error = "需要手动批准权限：bash", senderBotId = "bot-b")!!

        val reloaded = repository()
        val messages = reloaded.messagesFor(group.id).associateBy { it.id }
        assertEquals(BotGroupMessageStatus.COMPLETED, messages.getValue(done.id).status)
        for (id in listOf(running.id, queued.id, pending.id)) {
            val message = messages.getValue(id)
            assertEquals(BotGroupMessageStatus.FAILED, message.status)
            assertTrue(message.error!!.contains("中断"))
            assertTrue(message.error!!.contains("重启"))
        }
        assertEquals("partial", messages.getValue(running.id).text)
        val pendingError = messages.getValue(pending.id).error!!
        assertTrue(pendingError.contains("需要手动批准权限：bash"))
        assertTrue(pendingError.contains("中断"))
    }

    @Test
    fun `history count and text sizes are strictly capped`() {
        val repo = repository(ids = idSequence("g1", "m1", "m2", "m3", "m4", "m5"), maxMessages = 3)
        val group = repo.createGroup("Limited", listOf("bot-a", "bot-b"))
        val longText = "x".repeat(BotGroupRepository.MAX_MESSAGE_CHARS + 500)
        val longError = "e".repeat(BotGroupRepository.MAX_ERROR_CHARS + 100)
        val sent = mutableListOf<String>()
        repeat(5) { index ->
            val message =
                repo.appendMessage(
                    group.id,
                    "task",
                    BotGroupMessageRole.BOT,
                    text = if (index == 4) longText else "message-$index",
                    error = if (index == 4) longError else null,
                    senderBotId = "bot-a",
                    toolSummary = List(100) { com.movn.mcode.core.model.BotGroupToolSummary(" tool-$it ") },
                    attachments = List(20) { com.movn.mcode.core.model.BotGroupAttachment("f$it") },
                )!!
            sent += message.id
            if (index == 4) {
                assertEquals(BotGroupRepository.MAX_MESSAGE_CHARS, message.text.length)
                assertTrue(message.text.endsWith(BotGroupRepository.TRUNCATION_SUFFIX))
                assertEquals(BotGroupRepository.MAX_ERROR_CHARS, message.error!!.length)
                assertEquals(BotGroupRepository.MAX_TOOL_SUMMARIES, message.toolSummary.size)
                assertEquals(BotGroupRepository.MAX_ATTACHMENTS, message.attachments.size)
            }
        }
        val messages = repo.messagesFor(group.id)
        assertEquals(3, messages.size)
        assertEquals(sent.takeLast(3), messages.map { it.id })
        val reloaded = repository(ids = idSequence("unused"))
        assertEquals(3, reloaded.messagesFor(group.id).size)
    }

    @Test
    fun `deleting a bot cleans members sessions and drops groups below two members`() {
        val repo = repository(ids = idSequence("g1", "g2", "m1", "m2"))
        val squad = repo.createGroup("Squad", listOf("bot-a", "bot-b", "bot-c"))
        val duo = repo.createGroup("Duo", listOf("bot-a", "bot-b"))
        repo.saveMemberSession(squad.id, "bot-b", "local", "session-b")
        repo.saveMemberSession(squad.id, "bot-a", "local", "session-a")
        repo.saveMemberSession(duo.id, "bot-a", "local", "session-duo")
        repo.appendMessage(squad.id, "t", BotGroupMessageRole.USER, text = "hello")
        repo.appendMessage(duo.id, "t", BotGroupMessageRole.USER, text = "hi")

        assertTrue(repo.handleBotDeleted("bot-b"))
        assertNull(repo.memberSession(squad.id, "bot-b"))
        assertEquals(listOf("bot-a", "bot-c"), repo.group(squad.id)!!.memberBotIds)
        assertNotNull(repo.memberSession(squad.id, "bot-a"))
        assertNull(repo.group(duo.id))
        assertTrue(repo.messagesFor(duo.id).isEmpty())
        assertNull(repo.memberSession(duo.id, "bot-a"))
        assertEquals(1, repo.messagesFor(squad.id).size)

        assertTrue(repo.syncWithBots(setOf("bot-a")))
        assertNull(repo.group(squad.id))
        assertTrue(repo.messagesFor(squad.id).isEmpty())
        assertTrue(repo.groups.value.isEmpty())
        assertFalse(repo.syncWithBots(setOf("bot-a")))
        val reloaded = repository()
        assertTrue(reloaded.groups.value.isEmpty())
        assertTrue(reloaded.messages.value.isEmpty())
    }

    @Test
    fun `two repositories sharing a file merge their writes`() {
        val first = repository(ids = idSequence("g1"))
        val second = repository(ids = idSequence("g2"))
        val a = first.createGroup("Alpha", listOf("bot-a", "bot-b"))
        val b = second.createGroup("Beta", listOf("bot-b", "bot-c"))
        assertEquals(setOf(a.id, b.id), repository().groups.value.map { it.id }.toSet())

        second.renameGroup(a.id, "Alpha renamed")
        assertEquals("Alpha renamed", repository().group(a.id)!!.name)
        assertNotNull(repository().group(b.id))
    }

    @Test
    fun `message turn role and round persist across reload`() {
        val repo = repository(ids = idSequence("g1", "m1"))
        val group = repo.createGroup("Squad", listOf("bot-a", "bot-b"))
        val reason =
            repo.appendMessage(
                groupId = group.id,
                taskId = "task-1",
                role = BotGroupMessageRole.BOT,
                text = "working",
                round = 2,
                turnRole = BotGroupTurnRole.WORKER,
                senderBotId = "bot-b",
                senderName = "Beta",
            )!!
        assertEquals(BotGroupTurnRole.WORKER, reason.turnRole)
        assertEquals(2, reason.round)
        val loaded = repository().messagesFor(group.id).single()
        assertEquals(BotGroupTurnRole.WORKER, loaded.turnRole)
        assertEquals(2, loaded.round)
        assertEquals("working", loaded.text)
    }

    @Test
    fun `coordinator falls back when removed or missing and legacy round caps are ignored`() {
        val repo = repository(ids = idSequence("g1"))
        val group =
            repo.createGroup(
                "Squad",
                listOf("bot-a", "bot-b", "bot-c"),
                BotGroupOrchestration(coordinatorBotId = "bot-c"),
            )
        val updated = repo.updateMembers(group.id, listOf("bot-a", "bot-b"))!!
        assertEquals("bot-a", updated.orchestration.coordinatorBotId)
        assertEquals("bot-a", repo.group(group.id)!!.resolvedCoordinatorBotId)

        val legacyStore = File(directory, "legacy/groups.json")
        legacyStore.parentFile?.mkdirs()
        legacyStore.writeText(
            """
            {
              "schemaVersion": 1,
              "groups": [
                {
                  "id": "legacy",
                  "name": "Legacy",
                  "memberBotIds": ["bot-a", "bot-b"],
                  "orchestration": {
                    "mode": "SEQUENTIAL",
                    "maxAutoRounds": 10,
                    "maxTotalBotTurns": 25,
                    "turnTimeoutMillis": 30000
                  }
                }
              ]
            }
            """.trimIndent(),
            Charsets.UTF_8,
        )
        val legacy =
            BotGroupRepository(
                storeFile = legacyStore,
                botExists = { it in knownBots },
            ).group("legacy")!!
        assertEquals(BotGroupExecutionMode.SEQUENTIAL, legacy.orchestration.mode)
        assertEquals("bot-a", legacy.orchestration.coordinatorBotId)
        assertEquals(30_000L, legacy.orchestration.turnTimeoutMillis)
    }

    @Test
    fun `load sanitizes invalid groups orphan messages and duplicate ids`() {
        storeFile.parentFile?.mkdirs()
        storeFile.writeText(
            """
            {
              "schemaVersion": 1,
              "groups": [
                {"id": "g1", "name": "Valid", "memberBotIds": ["bot-a", "bot-b", "bot-a", "ghost"]},
                {"id": "g1", "name": "Duplicate", "memberBotIds": ["bot-a", "bot-b"]},
                {"id": "g-bad", "name": "Too few", "memberBotIds": ["bot-a", "ghost"]},
                {"id": "g-empty", "name": "   ", "memberBotIds": ["bot-a", "bot-b"]}
              ],
              "messages": [
                {"id": "m1", "groupId": "g1", "taskId": "t", "role": "USER", "status": "COMPLETED", "text": "hello", "timestampMillis": 5},
                {"id": "m1", "groupId": "g1", "taskId": "t", "role": "USER", "status": "COMPLETED", "text": "duplicate", "timestampMillis": 6},
                {"id": "m2", "groupId": "g-missing", "taskId": "t", "role": "USER", "status": "COMPLETED", "text": "orphan", "timestampMillis": 7},
                {"id": "m3", "groupId": "g1", "taskId": "t", "role": "BOT", "status": "RUNNING", "text": "partial", "timestampMillis": 8}
              ],
              "sessions": [
                {"groupId": "g1", "botId": "bot-a", "runtimeId": "local", "sessionId": "s1", "updatedAtMillis": 1},
                {"groupId": "g1", "botId": "ghost", "runtimeId": "local", "sessionId": "s2", "updatedAtMillis": 2}
              ]
            }
            """.trimIndent(),
            Charsets.UTF_8,
        )
        val repo = repository()
        val group = repo.groups.value.single()
        assertEquals("g1", group.id)
        assertEquals("Valid", group.name)
        assertEquals(listOf("bot-a", "bot-b"), group.memberBotIds)
        assertEquals(listOf("m1", "m3"), repo.messagesFor("g1").map { it.id })
        assertEquals("hello", repo.messagesFor("g1").first().text)
        assertEquals(BotGroupMessageStatus.FAILED, repo.messagesFor("g1").last().status)
        assertEquals("s1", repo.memberSession("g1", "bot-a")!!.sessionId)
        assertNull(repo.memberSession("g1", "ghost"))
    }

    private fun idSequence(vararg ids: String): () -> String {
        val iterator = ids.iterator()
        val fallback = AtomicInteger()
        return {
            if (iterator.hasNext()) iterator.next() else "generated-${fallback.incrementAndGet()}"
        }
    }
}
