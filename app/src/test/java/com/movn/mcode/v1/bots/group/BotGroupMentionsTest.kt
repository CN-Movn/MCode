package com.movn.mcode.v1.bots.group

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class BotGroupMentionsTest {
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
    }
}
