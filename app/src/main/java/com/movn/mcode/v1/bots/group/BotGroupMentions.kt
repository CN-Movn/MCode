package com.movn.mcode.v1.bots.group

/** Minimal member projection used by mention parsing and recipient previews. */
data class BotGroupMemberRef(
    val botId: String,
    val name: String,
)

data class BotGroupMentionScan(
    /** Distinct member bots explicitly named with `@Name`, in first-mention order. */
    val mentionedBotIds: List<String>,
    /** True when the text contains a broadcast alias such as `@all` or `@全体成员`. */
    val broadcastAlias: Boolean,
)

data class BotGroupRecipientPlan(
    /** Ordered, deduplicated recipients. Empty only for an invalid explicit target list. */
    val recipientBotIds: List<String>,
    /** True when the user message should be recorded and shown as a broadcast. */
    val broadcast: Boolean,
    /** Bot ids explicitly named in the text. */
    val matchedMentionBotIds: List<String>,
    /** True when no mention/selection was given and the message defaults to all members. */
    val defaultedToAllMembers: Boolean,
    /** True when no mention/selection was given and the message defaults to the group coordinator. */
    val defaultedToCoordinator: Boolean = false,
)

/**
 * Robust `@Bot` mention parser shared by the orchestration engine and the composer preview.
 *
 * Rules:
 * - Member names are trimmed and matched case-insensitively.
 * - Longest matching member name wins at each `@` (so `@Code Review` prefers "Code Review" over
 *   "Code" and supports names containing spaces; runs of whitespace match word separators).
 * - A mention must start at a word boundary (`@` not preceded by an ASCII word character, so
 *   e-mail-like `name@Bot` is not a mention) and end at a boundary: whitespace, punctuation,
 *   end-of-text or a non-ASCII-word character. `@Alice2` therefore does not mention "Alice".
 * - Duplicate mentions of the same Bot are collapsed; mention order is preserved.
 * - `@all`, `@everyone`, `@全体`, `@全体成员` and `@所有人` are broadcast aliases.
 * - With no explicit mention, explicit targets or broadcast request, routing defaults to all
 *   members as a broadcast so a plain group message never goes unanswered.
 */
object BotGroupMentions {
    /** Persist ids for dispatch. Resolve labels at the presentation boundary, even for old records. */
    fun labels(
        ids: List<String>,
        names: Map<String, String>,
        unknown: String,
    ): String = ids.distinct().joinToString(" ") { id ->
        "@" + (names[id]?.trim()?.takeUnless { it.isEmpty() || it == id } ?: unknown)
    }

    private val BROADCAST_ALIASES =
        listOf(
            "全体成员",
            "所有人",
            "everyone",
            "all",
            "全体",
        ).sortedByDescending { it.length }

    private data class NormalizedMember(
        val botId: String,
        val segments: List<String>,
        val nameLength: Int,
    )

    fun scan(
        text: String,
        members: List<BotGroupMemberRef>,
    ): BotGroupMentionScan {
        val normalizedMembers = normalizeMembers(members)
        val mentioned = LinkedHashSet<String>()
        var broadcastAlias = false
        val bounded = text.take(MAX_SCAN_CHARS)
        var index = 0
        while (index < bounded.length) {
            val at = bounded.indexOf('@', index)
            if (at < 0) break
            if (!isStartBoundary(bounded, at)) {
                index = at + 1
                continue
            }
            val nameStart = at + 1
            val alias = matchBroadcastAlias(bounded, nameStart)
            if (alias != null) {
                broadcastAlias = true
                index = nameStart + alias.length
                continue
            }
            val matched = normalizedMembers.firstNotNullOfOrNull { member -> matchMember(bounded, nameStart, member) }
            if (matched != null) {
                mentioned += matched.first.botId
                index = matched.second
            } else {
                index = at + 1
            }
        }
        return BotGroupMentionScan(
            mentionedBotIds = mentioned.toList(),
            broadcastAlias = broadcastAlias,
        )
    }

    fun parseMentionedBotIds(
        text: String,
        members: List<BotGroupMemberRef>,
    ): List<String> = scan(text, members).mentionedBotIds

    /**
     * Returns the unfinished `@query` at the end of [text] when the composer should show its
     * member picker, or null otherwise. A bare `@` at a word boundary yields an empty query.
     */
    fun mentionQueryAtEnd(text: String): String? {
        val at = text.lastIndexOf('@')
        if (at < 0) return null
        if (at > 0 && isAsciiWordChar(text[at - 1])) return null
        val suffix = text.substring(at + 1)
        if (suffix.any { it.isWhitespace() }) return null
        return suffix
    }

    /** Members matching the unfinished mention query, preserving speaking order. */
    fun filterMentionMembers(
        members: List<BotGroupMemberRef>,
        query: String,
    ): List<BotGroupMemberRef> {
        val trimmed = query.trim()
        if (trimmed.isEmpty()) return members
        return members.filter { member -> member.name.contains(trimmed, ignoreCase = true) }
    }

    /** Replaces the unfinished `@query` at the end of [text] with a complete `@name ` mention. */
    fun insertMention(
        text: String,
        memberName: String,
    ): String {
        val name = memberName.trim()
        if (name.isEmpty()) return text
        val at = text.lastIndexOf('@')
        val suffix = if (at >= 0) text.substring(at + 1) else null
        if (at < 0 || suffix == null || suffix.any { it.isWhitespace() }) {
            val separator = if (text.isEmpty() || text.endsWith(" ") || text.endsWith("\n")) "" else " "
            return "$text$separator@$name "
        }
        return text.substring(0, at) + "@$name "
    }

    fun resolveRecipients(
        text: String,
        members: List<BotGroupMemberRef>,
        broadcastRequested: Boolean = false,
        explicitTargetBotIds: List<String>? = null,
        coordinatorBotId: String? = null,
    ): BotGroupRecipientPlan {
        val orderedMembers = sanitizedMembers(members)
        val memberIds = orderedMembers.map { it.botId }
        val scan = scan(text, orderedMembers)

        if (explicitTargetBotIds != null) {
            val memberIdSet = memberIds.toSet()
            val targets =
                explicitTargetBotIds
                    .map { it.trim() }
                    .filter { it.isNotEmpty() && it in memberIdSet }
                    .distinct()
            return BotGroupRecipientPlan(
                recipientBotIds = targets,
                broadcast = false,
                matchedMentionBotIds = scan.mentionedBotIds,
                defaultedToAllMembers = false,
            )
        }
        if (broadcastRequested || scan.broadcastAlias) {
            return BotGroupRecipientPlan(
                recipientBotIds = memberIds,
                broadcast = true,
                matchedMentionBotIds = scan.mentionedBotIds,
                defaultedToAllMembers = false,
            )
        }
        if (scan.mentionedBotIds.isNotEmpty()) {
            return BotGroupRecipientPlan(
                recipientBotIds = scan.mentionedBotIds,
                broadcast = false,
                matchedMentionBotIds = scan.mentionedBotIds,
                defaultedToAllMembers = false,
            )
        }
        val coordinator = coordinatorBotId?.trim()?.takeIf { it in memberIds }
        if (coordinator != null) {
            return BotGroupRecipientPlan(
                recipientBotIds = listOf(coordinator),
                broadcast = false,
                matchedMentionBotIds = emptyList(),
                defaultedToAllMembers = false,
                defaultedToCoordinator = true,
            )
        }
        return BotGroupRecipientPlan(
            recipientBotIds = memberIds,
            broadcast = true,
            matchedMentionBotIds = emptyList(),
            defaultedToAllMembers = true,
        )
    }

    /**
     * Parses the worker targets a coordinator's reply dispatches. Mentions inside Markdown code,
     * block quotes or quoted prose are data rather than assignments and are ignored. A broadcast
     * alias (`@all`/`@全体成员`) dispatches every other member; the coordinator never dispatches
     * itself.
     */
    fun parseDispatchMentionedBotIds(
        text: String,
        members: List<BotGroupMemberRef>,
        selfBotId: String,
    ): List<String> {
        val cleaned = maskUnaddressedProse(text)
        val scan = scan(cleaned, members)
        val membersById = members.associateBy { it.botId }
        val targets =
            if (scan.broadcastAlias) {
                members.map { it.botId }
            } else {
                scan.mentionedBotIds
            }
        return targets.filter { it != selfBotId && it in membersById }
    }

    private val UNADDRESSED_PROSE =
        Regex(
            "```[\\s\\S]*?(?:```|\\z)" +
                "|~~~[\\s\\S]*?(?:~~~|\\z)" +
                "|`[^`\\n]*`" +
                "|^[ \\t]*>[^\\n]*" +
                "|“[^”]*”" +
                "|\"[^\"\\n]*\"",
            RegexOption.MULTILINE,
        )

    private fun maskUnaddressedProse(text: String): String =
        UNADDRESSED_PROSE.replace(text) { match -> " ".repeat(match.value.length) }

    private fun normalizeMembers(members: List<BotGroupMemberRef>): List<NormalizedMember> =
        sanitizedMembers(members)
            .mapNotNull { member ->
                val segments = member.name.trim().split(Regex("\\s+")).filter { it.isNotEmpty() }
                if (segments.isEmpty()) null else NormalizedMember(member.botId, segments, member.name.trim().length)
            }
            .sortedWith(compareByDescending<NormalizedMember> { it.segments.sumOf { it.length } }.thenByDescending { it.nameLength })

    private fun sanitizedMembers(members: List<BotGroupMemberRef>): List<BotGroupMemberRef> {
        val seen = mutableSetOf<String>()
        return members.mapNotNull { member ->
            val id = member.botId.trim()
            val name = member.name.trim()
            if (id.isEmpty() || name.isEmpty() || !seen.add(id)) null else BotGroupMemberRef(id, name)
        }
    }

    private fun matchBroadcastAlias(
        text: String,
        start: Int,
    ): String? =
        BROADCAST_ALIASES.firstOrNull { alias ->
            text.regionMatches(start, alias, 0, alias.length, ignoreCase = true) &&
                isEndBoundary(text, start + alias.length)
        }

    /** Returns the matched member and the index immediately after the matched name. */
    private fun matchMember(
        text: String,
        start: Int,
        member: NormalizedMember,
    ): Pair<NormalizedMember, Int>? {
        var cursor = start
        member.segments.forEachIndexed { segmentIndex, segment ->
            if (segmentIndex > 0) {
                val whitespaceStart = cursor
                while (cursor < text.length && text[cursor].isWhitespace()) cursor++
                if (cursor == whitespaceStart) return null
            }
            if (!text.regionMatches(cursor, segment, 0, segment.length, ignoreCase = true)) return null
            cursor += segment.length
        }
        if (!isEndBoundary(text, cursor)) return null
        return member to cursor
    }

    /** `@` must not sit inside an ASCII word (avoids matching `name@Bot`). */
    private fun isStartBoundary(
        text: String,
        at: Int,
    ): Boolean {
        if (at <= 0) return true
        return !isAsciiWordChar(text[at - 1])
    }

    /**
     * After a mention: end-of-text, whitespace/punctuation, or a non-ASCII-word character (CJK
     * text directly after a Latin Bot name is treated as a boundary). `@Alice2` does not match Alice.
     */
    private fun isEndBoundary(
        text: String,
        end: Int,
    ): Boolean {
        if (end >= text.length) return true
        return !isAsciiWordChar(text[end])
    }

    private fun isAsciiWordChar(ch: Char): Boolean =
        ch in 'a'..'z' || ch in 'A'..'Z' || ch in '0'..'9' || ch == '_'

    private const val MAX_SCAN_CHARS = 32_000
}
