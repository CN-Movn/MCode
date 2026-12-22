package com.movn.mcode.v1.bots.group

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class BotGroupMentionsTest {
    @Test
    fun `ids stay in routing and never become visible mention labels`() {
        val id = "5d4ae02e-db08-42f5-adae-953468899ecd"
        val refs = listOf(BotGroupMemberRef(id, "Code Review"))
        val targets = BotGroupMentions.parseMentionedBotIds("@Code Review please", refs)
        assertEquals(listOf(id), targets)
        assertEquals("@Code Review", BotGroupMentions.labels(targets, mapOf(id to "Code Review"), "Unknown"))
        assertEquals("@Reviewer", BotGroupMentions.labels(targets, mapOf(id to "Reviewer"), "Unknown"))
        assertEquals("@Unknown", BotGroupMentions.labels(targets, emptyMap(), "Unknown"))
        assertEquals("@Unknown", BotGroupMentions.labels(targets, mapOf(id to id), "Unknown"))
        assertTrue(BotGroupMentions.parseMentionedBotIds("@$id", refs).isEmpty())
    }

    private val members =
        listOf(
            BotGroupMemberRef("code", "Code"),
            BotGroupMemberRef("review", "Code Review"),
            BotGroupMemberRef("alice", "Alice"),
            BotGroupMemberRef("data", "Data Analyst"),
            BotGroupMemberRef("bob", "Bob"),
        )

    @Test
    fun `longest member name wins`() {
        val scan = BotGroupMentions.scan("@Code Review please review this", members)
        assertEquals(listOf("review"), scan.mentionedBotIds)
        assertFalse(scan.broadcastAlias)

        val plain = BotGroupMentions.scan("@Code please explain", members)
        assertEquals(listOf("code"), plain.mentionedBotIds)
    }

    @Test
    fun `punctuation boundaries and case-insensitive trimmed names`() {
        assertEquals(listOf("alice"), BotGroupMentions.parseMentionedBotIds("  @alice, check this!  ", members))
        assertEquals(listOf("alice"), BotGroupMentions.parseMentionedBotIds("@ALICE:", members))
        assertEquals(listOf("alice"), BotGroupMentions.parseMentionedBotIds("请@alice帮忙看看", members))
        assertEquals(emptyList<String>(), BotGroupMentions.parseMentionedBotIds("@Alice2 check this", members))
        assertEquals(emptyList<String>(), BotGroupMentions.parseMentionedBotIds("mail me at name@Alice.com", members))
        assertEquals(emptyList<String>(), BotGroupMentions.parseMentionedBotIds("@Alice_extra", members))
    }

    @Test
    fun `duplicate mentions are deduplicated in first-mention order`() {
        val text = "@Bob then @Alice and @bob again, plus @ALICE!"
        assertEquals(listOf("bob", "alice"), BotGroupMentions.parseMentionedBotIds(text, members))
    }

    @Test
    fun `names with spaces match flexible whitespace`() {
        assertEquals(listOf("data"), BotGroupMentions.parseMentionedBotIds("@Data Analyst, summarize", members))
        assertEquals(listOf("data"), BotGroupMentions.parseMentionedBotIds("@data   analyst summarize", members))
        assertEquals(listOf("review"), BotGroupMentions.parseMentionedBotIds("ask @code review now", members))
    }

    @Test
    fun `broadcast aliases request all members`() {
        val scan = BotGroupMentions.scan("@all please respond", members)
        assertTrue(scan.broadcastAlias)
        val plan = BotGroupMentions.resolveRecipients("@all please respond", members)
        assertTrue(plan.broadcast)
        assertEquals(members.map { it.botId }, plan.recipientBotIds)

        assertTrue(BotGroupMentions.scan("@全体成员 开会", members).broadcastAlias)
        assertTrue(BotGroupMentions.scan("@everyone hi", members).broadcastAlias)
        assertFalse(BotGroupMentions.scan("@alliance hi", members).broadcastAlias)
    }

    @Test
    fun `routing honors explicit mentions, explicit broadcast, targets and defaults to broadcast`() {
        val targeted = BotGroupMentions.resolveRecipients("@Bob and @bob, please check", members)
        assertEquals(listOf("bob"), targeted.recipientBotIds)
        assertFalse(targeted.broadcast)
        assertFalse(targeted.defaultedToAllMembers)
        assertEquals(listOf("bob"), targeted.matchedMentionBotIds)

        val broadcast = BotGroupMentions.resolveRecipients("@Bob please check", members, broadcastRequested = true)
        assertTrue(broadcast.broadcast)
        assertEquals(members.map { it.botId }, broadcast.recipientBotIds)

        val explicit = BotGroupMentions.resolveRecipients("hello", members, explicitTargetBotIds = listOf("bob", "ghost", "alice"))
        assertEquals(listOf("bob", "alice"), explicit.recipientBotIds)
        assertFalse(explicit.broadcast)

        val defaulted = BotGroupMentions.resolveRecipients("hello everyone", members)
        assertTrue(defaulted.defaultedToAllMembers)
        assertTrue(defaulted.broadcast)
        assertEquals(members.map { it.botId }, defaulted.recipientBotIds)

        val none = BotGroupMentions.resolveRecipients("hello", members, explicitTargetBotIds = listOf("ghost"))
        assertTrue(none.recipientBotIds.isEmpty())

        val coordinatorDefault = BotGroupMentions.resolveRecipients("hello", members, coordinatorBotId = "alice")
        assertTrue(coordinatorDefault.defaultedToCoordinator)
        assertFalse(coordinatorDefault.defaultedToAllMembers)
        assertFalse(coordinatorDefault.broadcast)
        assertEquals(listOf("alice"), coordinatorDefault.recipientBotIds)

        val coordinatorMentioned =
            BotGroupMentions.resolveRecipients("@Bob please check", members, coordinatorBotId = "alice")
        assertFalse(coordinatorMentioned.defaultedToCoordinator)
        assertEquals(listOf("bob"), coordinatorMentioned.recipientBotIds)
    }

    @Test
    fun `coordinator dispatch mentions skip code quotes and self`() {
        val text =
            """
            Plan: @Bob: implement it, @Code Review: verify it.
            ```kotlin
            val user = "@Alice @Data Analyst"
            ```
            `@Data Analyst` in inline code
            > @Data Analyst in a quote
            "@Data Analyst" in quoted prose
            @Alice do not dispatch yourself
            """.trimIndent()
        assertEquals(
            listOf("bob", "review"),
            BotGroupMentions.parseDispatchMentionedBotIds(text, members, selfBotId = "alice"),
        )
        assertEquals(
            listOf("code", "review", "data", "bob"),
            BotGroupMentions.parseDispatchMentionedBotIds("@all please work", members, selfBotId = "alice"),
        )
        assertTrue(
            BotGroupMentions.parseDispatchMentionedBotIds("Only @Alice here", members, selfBotId = "alice").isEmpty(),
        )
    }

    @Test
    fun `typing at opens a mention query and selecting a member inserts the mention`() {
        org.junit.Assert.assertNull(BotGroupMentions.mentionQueryAtEnd("plain message"))
        org.junit.Assert.assertNull(BotGroupMentions.mentionQueryAtEnd("mail me at name@Alice.com"))
        org.junit.Assert.assertNull(BotGroupMentions.mentionQueryAtEnd("hello @Alice "))

        assertEquals("", BotGroupMentions.mentionQueryAtEnd("hello @"))
        assertEquals("al", BotGroupMentions.mentionQueryAtEnd("hello @al"))
        assertEquals("ali", BotGroupMentions.mentionQueryAtEnd("@ali"))

        assertEquals(members, BotGroupMentions.filterMentionMembers(members, ""))
        assertEquals(
            listOf("alice", "data"),
            BotGroupMentions.filterMentionMembers(members, "AL").map { it.botId },
        )
        assertEquals(
            listOf("alice"),
            BotGroupMentions.filterMentionMembers(members, "ali").map { it.botId },
        )

        assertEquals("请 @Alice ", BotGroupMentions.insertMention("请 @ali", "Alice"))
        assertEquals("@Bob ", BotGroupMentions.insertMention("@", "Bob"))
        assertEquals("hello @Bob ", BotGroupMentions.insertMention("hello", "Bob"))
        assertEquals(
            listOf("bob"),
            BotGroupMentions.parseMentionedBotIds(
                BotGroupMentions.insertMention("@al", "Bob"),
                members,
            ),
        )
    }
}
