package com.movn.mcode.v1.bots.group

import android.content.Context
import com.movn.mcode.core.model.BotGroup
import com.movn.mcode.core.model.BotGroupAttachment
import com.movn.mcode.core.model.BotGroupExecutionMode
import com.movn.mcode.core.model.BotGroupMemberSession
import com.movn.mcode.core.model.BotGroupMessage
import com.movn.mcode.core.model.BotGroupMessageRole
import com.movn.mcode.core.model.BotGroupMessageStatus
import com.movn.mcode.core.model.BotGroupOrchestration
import com.movn.mcode.core.model.BotGroupToolSummary
import com.movn.mcode.core.model.BotGroupTurnRole
import com.movn.mcode.v1.bots.BotRepository
import java.io.File
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.locks.ReentrantLock
import kotlin.concurrent.withLock
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

/**
 * Durable, local-first storage for multi-Bot group chats.
 *
 * Everything lives in `files/bots/groups.json` and is written through a staged temp file plus an
 * atomic rename, keeping a last-known-good `groups.json.bak`. A corrupt or missing main file is
 * recovered from the backup when possible; the damaged file is quarantined on the next write.
 * A path-scoped lock serialises reads and writes across repository instances in the same process,
 * and every mutation is transactional: if persisting fails the in-memory snapshot is rolled back.
 *
 * Group data is intentionally independent from [BotRepository]'s individual conversations and
 * memory: the repository only reads Bot existence through [botExists], never writes any Bot memory
 * or conversation link, and stores its own per-member session mapping.
 */
class BotGroupRepository(
    private val storeFile: File,
    private val clock: () -> Long = System::currentTimeMillis,
    private val idGenerator: () -> String = { UUID.randomUUID().toString() },
    private val botExists: (String) -> Boolean = { true },
    private val maxMessagesPerGroup: Int = MAX_MESSAGES_PER_GROUP,
) {
    constructor(context: Context, bots: BotRepository) : this(
        storeFile = File(context.filesDir, "bots/groups.json"),
        botExists = { bots.blob(it) != null },
    )

    constructor(context: Context) : this(File(context.filesDir, "bots/groups.json"))

    init {
        require(maxMessagesPerGroup > 0) { "maxMessagesPerGroup must be positive" }
    }

    private val json =
        Json {
            ignoreUnknownKeys = true
            encodeDefaults = true
            prettyPrint = true
        }
    private val storeDirectory = storeFile.parentFile ?: File(".")
    private val backupFile = File(storeDirectory, "${storeFile.name}.bak")

    private val lock = sharedLocks.computeIfAbsent(fileKey(storeFile)) { ReentrantLock() }
    private val boot: BootState =
        lock.withLock {
            val snapshot = readStoreFileLocked()
            val load = loadStoreLocked(snapshot)
            BootState(load = load, fingerprint = snapshot.fingerprint)
        }
    private var storedGroups: List<StoredBotGroup> = boot.load.groups
    private var storedMessages: List<StoredBotGroupMessage> = boot.load.messages
    private var storedSessions: List<StoredBotMemberSession> = boot.load.sessions
    private var storedKnownSessionIds: List<String> = boot.load.knownSessionIds
    private var corruptBackupPending: Boolean = boot.load.corrupt
    private var lastObservedFingerprint: FileFingerprint? = boot.fingerprint

    private val mutableGroups = MutableStateFlow(sortedGroups(storedGroups.map { it.toModel() }))
    val groups: StateFlow<List<BotGroup>> = mutableGroups.asStateFlow()

    private val mutableMessages =
        MutableStateFlow(
            storedMessages
                .map { it.toModel() }
                .groupBy { it.groupId }
                .mapValues { (_, messages) -> messages.sortedBy { it.timestampMillis } },
        )
    val messages: StateFlow<Map<String, List<BotGroupMessage>>> = mutableMessages.asStateFlow()

    private val mutableMemberSessions = MutableStateFlow(storedSessions.map { it.toModel() })
    /** Per-member runtime session mappings, exposed so those internal sessions stay out of Home chat lists. */
    val memberSessions: StateFlow<List<BotGroupMemberSession>> = mutableMemberSessions.asStateFlow()

    private fun collectOwnedSessionIds(): Set<String> {
        val ids = LinkedHashSet<String>()
        storedKnownSessionIds.forEach { raw ->
            raw.trim().takeIf { it.isNotEmpty() }?.let(ids::add)
        }
        storedSessions.forEach { stored ->
            stored.sessionId.trim().takeIf { it.isNotEmpty() }?.let(ids::add)
        }
        // Older group turns keep their sessionId on the message record even after the member's
        // latest-session mapping advances; hide those historical sessions from Home too.
        storedMessages.forEach { stored ->
            stored.sessionId?.trim()?.takeIf { it.isNotEmpty() }?.let(ids::add)
        }
        return ids
    }

    private fun rememberKnownSessionIdsLocked(sessionIds: Collection<String?>) {
        val merged = LinkedHashSet(storedKnownSessionIds)
        sessionIds.forEach { raw ->
            raw?.trim()?.takeIf { it.isNotEmpty() }?.let(merged::add)
        }
        if (merged.size == storedKnownSessionIds.size) return
        storedKnownSessionIds = merged.toList().takeLast(MAX_TRACKED_SESSION_IDS)
    }

    private val mutableOwnedSessionIds = MutableStateFlow(collectOwnedSessionIds())
    /** Every runtime session owned by a group turn (current, deleted and historical), for Home hiding. */
    val ownedSessionIds: StateFlow<Set<String>> = mutableOwnedSessionIds.asStateFlow()

    private val mutableLoadError = MutableStateFlow(boot.load.error)
    val loadError: StateFlow<String?> = mutableLoadError.asStateFlow()

    fun group(id: String): BotGroup? = lock.withLock { storedGroups.firstOrNull { it.id == id }?.toModel() }

    fun messagesFor(groupId: String): List<BotGroupMessage> = mutableMessages.value[groupId].orEmpty()

    fun createGroup(
        name: String,
        memberBotIds: List<String>,
        orchestration: BotGroupOrchestration = BotGroupOrchestration(),
    ): BotGroup =
        lock.withLock {
            syncFromDiskIfChangedLocked()
            val normalizedName = validateName(name)
            val members = validateMembers(memberBotIds)
            require(storedGroups.size < MAX_GROUPS) { "群聊数量已达到上限 $MAX_GROUPS" }
            val now = clock()
            val group =
                BotGroup(
                    id = idGenerator(),
                    name = normalizedName,
                    memberBotIds = members,
                    orchestration = sanitizeOrchestration(orchestration, members),
                    createdAtMillis = now,
                    updatedAtMillis = now,
                )
            transactLocked {
                storedGroups = storedGroups + group.toStored()
            }
            group
        }

    fun updateGroup(
        groupId: String,
        name: String,
        memberBotIds: List<String>,
        orchestration: BotGroupOrchestration,
    ): BotGroup? =
        lock.withLock {
            syncFromDiskIfChangedLocked()
            val index = storedGroups.indexOfFirst { it.id == groupId }
            if (index < 0) return null
            val normalizedName = validateName(name)
            val members = validateMembers(memberBotIds)
            val existing = storedGroups[index]
            val removedMembers = existing.memberBotIds.filterNot { it in members }
            val updated =
                existing.copy(
                    name = normalizedName,
                    memberBotIds = members,
                    orchestration = sanitizeOrchestration(orchestration, members).toStored(),
                    updatedAtMillis = clock(),
                )
            transactLocked {
                storedGroups = storedGroups.toMutableList().also { it[index] = updated }
                if (removedMembers.isNotEmpty()) {
                    storedSessions =
                        storedSessions.filterNot { it.groupId == groupId && it.botId in removedMembers }
                }
            }
            updated.toModel()
        }

    fun renameGroup(groupId: String, name: String): BotGroup? =
        lock.withLock {
            syncFromDiskIfChangedLocked()
            val index = storedGroups.indexOfFirst { it.id == groupId }
            if (index < 0) return null
            val normalizedName = validateName(name)
            val updated = storedGroups[index].copy(name = normalizedName, updatedAtMillis = clock())
            transactLocked {
                storedGroups = storedGroups.toMutableList().also { it[index] = updated }
            }
            updated.toModel()
        }

    fun setPinned(groupId: String, pinned: Boolean): Boolean = mutateGroup(groupId) { it.copy(pinned = pinned) }

    fun setArchived(groupId: String, archived: Boolean): Boolean = mutateGroup(groupId) { it.copy(archived = archived) }

    private fun mutateGroup(
        groupId: String,
        transform: (StoredBotGroup) -> StoredBotGroup,
    ): Boolean =
        lock.withLock {
            syncFromDiskIfChangedLocked()
            val index = storedGroups.indexOfFirst { it.id == groupId }
            if (index < 0) return false
            val updated = transform(storedGroups[index]).copy(updatedAtMillis = clock())
            transactLocked {
                storedGroups = storedGroups.toMutableList().also { it[index] = updated }
            }
            true
        }

    fun updateMembers(groupId: String, memberBotIds: List<String>): BotGroup? =
        lock.withLock {
            syncFromDiskIfChangedLocked()
            val index = storedGroups.indexOfFirst { it.id == groupId }
            if (index < 0) return null
            val members = validateMembers(memberBotIds)
            val existing = storedGroups[index]
            val removedMembers = existing.memberBotIds.filterNot { it in members }
            val nextOrchestration =
                sanitizeOrchestration(existing.orchestration.toModel(), members).toStored()
            val updated =
                existing.copy(
                    memberBotIds = members,
                    orchestration = nextOrchestration,
                    updatedAtMillis = clock(),
                )
            transactLocked {
                storedGroups = storedGroups.toMutableList().also { it[index] = updated }
                if (removedMembers.isNotEmpty()) {
                    storedSessions =
                        storedSessions.filterNot { it.groupId == groupId && it.botId in removedMembers }
                }
            }
            updated.toModel()
        }

    fun updateOrchestration(groupId: String, orchestration: BotGroupOrchestration): BotGroup? =
        lock.withLock {
            syncFromDiskIfChangedLocked()
            val index = storedGroups.indexOfFirst { it.id == groupId }
            if (index < 0) return null
            val existing = storedGroups[index]
            val updated =
                existing.copy(
                    orchestration = sanitizeOrchestration(orchestration, existing.memberBotIds).toStored(),
                    updatedAtMillis = clock(),
                )
            transactLocked {
                storedGroups = storedGroups.toMutableList().also { it[index] = updated }
            }
            updated.toModel()
        }

    fun deleteGroup(groupId: String): Boolean =
        lock.withLock {
            syncFromDiskIfChangedLocked()
            if (storedGroups.none { it.id == groupId }) return false
            transactLocked {
                storedGroups = storedGroups.filterNot { it.id == groupId }
                storedMessages = storedMessages.filterNot { it.groupId == groupId }
                storedSessions = storedSessions.filterNot { it.groupId == groupId }
            }
            true
        }

    /**
     * Appends a message to a group. History count and text sizes are strictly capped; oldest
     * messages are dropped when the per-group cap is reached.
     */
    @Suppress("LongParameterList")
    fun appendMessage(
        groupId: String,
        taskId: String,
        role: BotGroupMessageRole,
        status: BotGroupMessageStatus = BotGroupMessageStatus.COMPLETED,
        text: String = "",
        senderBotId: String? = null,
        senderName: String? = null,
        senderRole: String? = null,
        senderAgent: String? = null,
        senderModel: String? = null,
        error: String? = null,
        round: Int = 0,
        turnRole: BotGroupTurnRole = BotGroupTurnRole.DIRECT,
        mentions: List<String> = emptyList(),
        broadcast: Boolean = false,
        replyToMessageId: String? = null,
        replyToBotId: String? = null,
        sessionId: String? = null,
        runtimeId: String? = null,
        durationMillis: Long? = null,
        toolSummary: List<BotGroupToolSummary> = emptyList(),
        attachments: List<BotGroupAttachment> = emptyList(),
    ): BotGroupMessage? =
        lock.withLock {
            syncFromDiskIfChangedLocked()
            val groupIndex = storedGroups.indexOfFirst { it.id == groupId }
            if (groupIndex < 0) return null
            val now = clock()
            val message =
                BotGroupMessage(
                    id = idGenerator(),
                    groupId = groupId,
                    taskId = taskId.trim().take(MAX_ID_CHARS).ifBlank { idGenerator() },
                    timestampMillis = now,
                    role = role,
                    status = status,
                    senderBotId = senderBotId?.trim()?.takeIf { it.isNotEmpty() }?.take(MAX_ID_CHARS),
                    senderName = senderName?.trim()?.takeIf { it.isNotEmpty() }?.take(MAX_LABEL_CHARS),
                    senderRole = senderRole?.trim()?.takeIf { it.isNotEmpty() }?.take(MAX_LABEL_CHARS),
                    senderAgent = senderAgent?.trim()?.takeIf { it.isNotEmpty() }?.take(MAX_LABEL_CHARS),
                    senderModel = senderModel?.trim()?.takeIf { it.isNotEmpty() }?.take(MAX_LABEL_CHARS),
                    text = sanitizeText(text, MAX_MESSAGE_CHARS),
                    error = error?.trim()?.takeIf { it.isNotEmpty() }?.let { sanitizeText(it, MAX_ERROR_CHARS) },
                    round = round.coerceAtLeast(0),
                    turnRole = turnRole,
                    mentions = sanitizeIds(mentions),
                    broadcast = broadcast,
                    replyToMessageId = replyToMessageId?.trim()?.takeIf { it.isNotEmpty() }?.take(MAX_ID_CHARS),
                    replyToBotId = replyToBotId?.trim()?.takeIf { it.isNotEmpty() }?.take(MAX_ID_CHARS),
                    sessionId = sessionId?.trim()?.takeIf { it.isNotEmpty() }?.take(MAX_SESSION_FIELD_CHARS),
                    runtimeId = runtimeId?.trim()?.takeIf { it.isNotEmpty() }?.take(MAX_SESSION_FIELD_CHARS),
                    durationMillis = durationMillis?.coerceAtLeast(0L),
                    toolSummary = sanitizeToolSummary(toolSummary),
                    attachments = sanitizeAttachments(attachments),
                    updatedAtMillis = now,
                )
            val stored = message.toStored()
            transactLocked {
                rememberKnownSessionIdsLocked(listOf(message.sessionId))
                var nextMessages = storedMessages + stored
                val groupMessages = nextMessages.filter { it.groupId == groupId }
                if (groupMessages.size > maxMessagesPerGroup) {
                    val dropIds = groupMessages.take(groupMessages.size - maxMessagesPerGroup).mapTo(mutableSetOf()) { it.id }
                    nextMessages = nextMessages.filterNot { it.id in dropIds }
                }
                storedMessages = nextMessages
                storedGroups =
                    storedGroups.toMutableList().also { list ->
                        list[groupIndex] = list[groupIndex].copy(updatedAtMillis = now)
                    }
            }
            message
        }

    /**
     * Updates one message. With [persist] false the change is published in memory only, which the
     * orchestrator uses for high-frequency streamed deltas; the final update is always persisted.
     */
    fun updateMessage(
        groupId: String,
        messageId: String,
        persist: Boolean = true,
        transform: (BotGroupMessage) -> BotGroupMessage,
    ): BotGroupMessage? =
        lock.withLock {
            if (persist) syncFromDiskIfChangedLocked()
            val index = storedMessages.indexOfFirst { it.groupId == groupId && it.id == messageId }
            if (index < 0) return null
            val now = clock()
            val existing = storedMessages[index].toModel()
            val transformed =
                sanitizeMessage(
                    transform(existing).copy(
                        id = existing.id,
                        groupId = existing.groupId,
                        taskId = existing.taskId,
                        timestampMillis = existing.timestampMillis,
                        role = existing.role,
                        updatedAtMillis = now,
                    ),
                    validGroupIds = null,
                )
            val stored = transformed.toStored()
            if (persist) {
                transactLocked {
                    rememberKnownSessionIdsLocked(listOf(transformed.sessionId))
                    storedMessages = storedMessages.toMutableList().also { it[index] = stored }
                    storedGroups =
                        storedGroups.map { group ->
                            if (group.id == groupId) group.copy(updatedAtMillis = now) else group
                        }
                }
            } else {
                rememberKnownSessionIdsLocked(listOf(transformed.sessionId))
                storedMessages = storedMessages.toMutableList().also { it[index] = stored }
                publishLocked()
            }
            transformed
        }

    /** Marks every queued/running message of a task as cancelled in one persisted transaction. */
    fun cancelActiveMessages(
        groupId: String,
        taskId: String,
        reason: String = "已取消",
        cancelledAtMillis: Long = clock(),
    ): List<BotGroupMessage> =
        lock.withLock {
            syncFromDiskIfChangedLocked()
            val now = cancelledAtMillis
            val cancelled = mutableListOf<BotGroupMessage>()
            val updated = storedMessages.map { stored ->
                val active =
                    stored.groupId == groupId &&
                        stored.taskId == taskId &&
                        (stored.status == BotGroupMessageStatus.QUEUED.name ||
                            stored.status == BotGroupMessageStatus.RUNNING.name)
                if (!active) {
                    stored
                } else {
                    val model =
                        stored.toModel().copy(
                            status = BotGroupMessageStatus.CANCELLED,
                            error = sanitizeText(reason, MAX_ERROR_CHARS),
                            updatedAtMillis = now,
                        )
                    cancelled += model
                    model.toStored()
                }
            }
            if (cancelled.isEmpty()) return emptyList()
            transactLocked {
                storedMessages = updated
                storedGroups =
                    storedGroups.map { group ->
                        if (group.id == groupId) group.copy(updatedAtMillis = now) else group
                    }
            }
            cancelled
        }

    /** Removes a deleted Bot from every group, dropping groups that fall below two members. */
    fun handleBotDeleted(botId: String): Boolean =
        lock.withLock {
            syncFromDiskIfChangedLocked()
            val missing = storedGroups
                .flatMap { it.memberBotIds }
                .toSet()
                .filter { it == botId }
                .toSet()
            if (missing.isEmpty()) return false
            applyMissingBotsLocked(missing)
            true
        }

    /**
     * Reconciles group membership with the current Bot ids. Members no longer present are removed
     * (with their session mappings); groups with fewer than two valid members are deleted with
     * their history.
     */
    fun syncWithBots(existingBotIds: Set<String>): Boolean =
        lock.withLock {
            syncFromDiskIfChangedLocked()
            val missing =
                storedGroups
                    .flatMap { it.memberBotIds }
                    .filterNot { it in existingBotIds }
                    .toSet()
            if (missing.isEmpty()) {
                // Still drop groups/messages that violate the invariant (e.g. from external edits).
                val invalidGroups = storedGroups.filter { distinctNonBlank(it.memberBotIds).size < BotGroupOrchestration.MIN_MEMBERS }
                if (invalidGroups.isEmpty()) return false
                val dropIds = invalidGroups.mapTo(mutableSetOf()) { it.id }
                transactLocked {
                    storedGroups = storedGroups.filterNot { it.id in dropIds }
                    storedMessages = storedMessages.filterNot { it.groupId in dropIds }
                    storedSessions = storedSessions.filterNot { it.groupId in dropIds }
                }
                return true
            }
            applyMissingBotsLocked(missing)
            true
        }

    private fun applyMissingBotsLocked(missingBotIds: Set<String>) {
        val now = clock()
        val dropGroupIds = mutableSetOf<String>()
        val nextGroups =
            storedGroups.mapNotNull { stored ->
                val remaining = stored.memberBotIds.filterNot { it in missingBotIds }.distinct()
                if (remaining.size < BotGroupOrchestration.MIN_MEMBERS) {
                    dropGroupIds += stored.id
                    null
                } else {
                    val coordinator =
                        stored.orchestration.coordinatorBotId?.takeIf { it in remaining }
                            ?: remaining.first()
                    if (remaining != stored.memberBotIds || stored.orchestration.coordinatorBotId != coordinator) {
                        stored.copy(
                            memberBotIds = remaining,
                            orchestration = stored.orchestration.copy(coordinatorBotId = coordinator),
                            updatedAtMillis = now,
                        )
                    } else {
                        stored
                    }
                }
            }
        transactLocked {
            storedGroups = nextGroups
            if (dropGroupIds.isNotEmpty()) {
                storedMessages = storedMessages.filterNot { it.groupId in dropGroupIds }
                storedSessions = storedSessions.filterNot { it.groupId in dropGroupIds }
            }
            storedSessions =
                storedSessions.filterNot { session ->
                    session.botId in missingBotIds ||
                        (session.groupId in storedGroups.map { it.id } &&
                            storedGroups.firstOrNull { it.id == session.groupId }?.memberBotIds?.contains(session.botId) == false)
                }
        }
    }

    // --- Per-member runtime session mapping (independent from Bot conversation links) ---

    fun memberSession(groupId: String, botId: String): BotGroupMemberSession? =
        lock.withLock {
            storedSessions
                .firstOrNull { it.groupId == groupId && it.botId == botId }
                ?.toModel()
        }

    fun memberSessionsFor(groupId: String): List<BotGroupMemberSession> =
        lock.withLock { storedSessions.filter { it.groupId == groupId }.map { it.toModel() } }

    fun saveMemberSession(
        groupId: String,
        botId: String,
        runtimeId: String,
        sessionId: String,
        workspacePath: String = "",
        title: String = "",
    ): BotGroupMemberSession? =
        lock.withLock {
            syncFromDiskIfChangedLocked()
            val group = storedGroups.firstOrNull { it.id == groupId } ?: return null
            if (botId !in group.memberBotIds) return null
            val normalizedSessionId = sessionId.trim()
            val normalizedRuntimeId = runtimeId.trim()
            if (normalizedSessionId.isEmpty() || normalizedRuntimeId.isEmpty()) return null
            val now = clock()
            val mapping =
                BotGroupMemberSession(
                    groupId = groupId,
                    botId = botId,
                    runtimeId = normalizedRuntimeId.take(MAX_SESSION_FIELD_CHARS),
                    sessionId = normalizedSessionId.take(MAX_SESSION_FIELD_CHARS),
                    workspacePath = workspacePath.trim().take(MAX_WORKSPACE_CHARS),
                    title = title.trim().take(MAX_LABEL_CHARS),
                    updatedAtMillis = now,
                )
            transactLocked {
                rememberKnownSessionIdsLocked(listOf(normalizedSessionId))
                storedSessions =
                    storedSessions.filterNot { it.groupId == groupId && it.botId == botId } +
                        mapping.toStored()
            }
            mapping
        }

    fun removeMemberSession(groupId: String, botId: String): Boolean =
        lock.withLock {
            syncFromDiskIfChangedLocked()
            if (storedSessions.none { it.groupId == groupId && it.botId == botId }) return false
            transactLocked {
                storedSessions = storedSessions.filterNot { it.groupId == groupId && it.botId == botId }
            }
            true
        }

    fun reloadFromDisk() {
        lock.withLock {
            val snapshot = readStoreFileLocked()
            val store = loadStoreLocked(snapshot)
            storedGroups = store.groups
            storedMessages = store.messages
            storedSessions = store.sessions
            storedKnownSessionIds = store.knownSessionIds
            corruptBackupPending = store.corrupt
            lastObservedFingerprint = snapshot.fingerprint
            mutableLoadError.value = store.error
            publishLocked()
        }
    }

    // --- Validation / sanitisation ---

    private fun validateName(name: String): String {
        val normalized = name.trim()
        require(normalized.isNotEmpty()) { "群聊名称不能为空" }
        require(normalized.length <= MAX_GROUP_NAME_CHARS) {
            "群聊名称不能超过 $MAX_GROUP_NAME_CHARS 个字符"
        }
        return normalized
    }

    private fun validateMembers(memberBotIds: List<String>): List<String> {
        val normalized = memberBotIds.map { it.trim() }
        require(normalized.all { it.isNotEmpty() }) { "群聊成员不能为空" }
        require(normalized.size == normalized.distinct().size) { "群聊成员不能重复" }
        require(normalized.size >= BotGroupOrchestration.MIN_MEMBERS) {
            "群聊至少需要 ${BotGroupOrchestration.MIN_MEMBERS} 个不同的 Bot"
        }
        require(normalized.size <= BotGroupOrchestration.MAX_MEMBERS) {
            "群聊最多支持 ${BotGroupOrchestration.MAX_MEMBERS} 个 Bot"
        }
        require(normalized.all { it.length <= MAX_ID_CHARS }) { "Bot ID 过长" }
        normalized.forEach { id ->
            require(botExists(id)) { "Bot 不存在或已删除：$id" }
        }
        return normalized
    }

    private fun sanitizeOrchestration(
        orchestration: BotGroupOrchestration,
        memberBotIds: List<String>,
    ): BotGroupOrchestration {
        val coordinator =
            orchestration.coordinatorBotId?.trim()?.takeIf { it in memberBotIds }
                ?: memberBotIds.firstOrNull()
        return orchestration.copy(
            coordinatorBotId = coordinator,
            turnTimeoutMillis =
                orchestration.turnTimeoutMillis.coerceIn(
                    BotGroupOrchestration.MIN_TURN_TIMEOUT_MILLIS,
                    BotGroupOrchestration.MAX_TURN_TIMEOUT_MILLIS,
                ),
        )
    }

    private fun sanitizeMessage(
        message: BotGroupMessage,
        validGroupIds: Set<String>?,
    ): BotGroupMessage {
        val id = message.id.trim().take(MAX_ID_CHARS)
        val groupId = message.groupId.trim().take(MAX_ID_CHARS)
        if (validGroupIds != null && groupId !in validGroupIds) {
            return message.copy(id = id.ifEmpty { UUID.randomUUID().toString() }, groupId = groupId)
        }
        return message.copy(
            id = id.ifEmpty { UUID.randomUUID().toString() },
            groupId = groupId,
            taskId = message.taskId.trim().take(MAX_ID_CHARS).ifBlank { id },
            role = message.role,
            status = message.status,
            senderBotId = message.senderBotId?.trim()?.takeIf { it.isNotEmpty() }?.take(MAX_ID_CHARS),
            senderName = message.senderName?.trim()?.takeIf { it.isNotEmpty() }?.take(MAX_LABEL_CHARS),
            senderRole = message.senderRole?.trim()?.takeIf { it.isNotEmpty() }?.take(MAX_LABEL_CHARS),
            senderAgent = message.senderAgent?.trim()?.takeIf { it.isNotEmpty() }?.take(MAX_LABEL_CHARS),
            senderModel = message.senderModel?.trim()?.takeIf { it.isNotEmpty() }?.take(MAX_LABEL_CHARS),
            text = sanitizeText(message.text, MAX_MESSAGE_CHARS),
            error = message.error?.trim()?.takeIf { it.isNotEmpty() }?.let { sanitizeText(it, MAX_ERROR_CHARS) },
            round = message.round.coerceAtLeast(0),
            mentions = sanitizeIds(message.mentions),
            replyToMessageId = message.replyToMessageId?.trim()?.takeIf { it.isNotEmpty() }?.take(MAX_ID_CHARS),
            replyToBotId = message.replyToBotId?.trim()?.takeIf { it.isNotEmpty() }?.take(MAX_ID_CHARS),
            sessionId = message.sessionId?.trim()?.takeIf { it.isNotEmpty() }?.take(MAX_SESSION_FIELD_CHARS),
            runtimeId = message.runtimeId?.trim()?.takeIf { it.isNotEmpty() }?.take(MAX_SESSION_FIELD_CHARS),
            durationMillis = message.durationMillis?.coerceAtLeast(0L),
            toolSummary = sanitizeToolSummary(message.toolSummary),
            attachments = sanitizeAttachments(message.attachments),
        )
    }

    private fun sanitizeIds(ids: List<String>): List<String> =
        ids.mapNotNull { id -> id.trim().take(MAX_ID_CHARS).takeIf { it.isNotEmpty() } }
            .distinct()
            .take(MAX_MENTIONS)

    private fun sanitizeToolSummary(tools: List<BotGroupToolSummary>): List<BotGroupToolSummary> =
        tools.take(MAX_TOOL_SUMMARIES).map { tool ->
            BotGroupToolSummary(
                name = tool.name.trim().take(MAX_TOOL_NAME_CHARS).ifEmpty { "tool" },
                status = tool.status.trim().take(MAX_STATUS_CHARS).ifEmpty { "completed" },
                title = tool.title?.trim()?.takeIf { it.isNotEmpty() }?.take(MAX_TOOL_TITLE_CHARS),
            )
        }

    private fun sanitizeAttachments(attachments: List<BotGroupAttachment>): List<BotGroupAttachment> =
        attachments.take(MAX_ATTACHMENTS).map { attachment ->
            BotGroupAttachment(
                filename = attachment.filename.trim().take(MAX_ATTACHMENT_NAME_CHARS),
                mime = attachment.mime.trim().take(MAX_ATTACHMENT_MIME_CHARS),
                workspacePath = attachment.workspacePath?.trim()?.takeIf { it.isNotEmpty() }?.take(MAX_WORKSPACE_CHARS),
            )
        }

    private fun sanitizeText(
        text: String,
        maxChars: Int,
    ): String {
        if (text.length <= maxChars) return text
        val suffix = TRUNCATION_SUFFIX
        val limit = (maxChars - suffix.length).coerceAtLeast(0)
        var end = limit
        if (end > 0 && end < text.length && text[end - 1].isHighSurrogate()) end -= 1
        return text.substring(0, end) + suffix
    }

    // --- Persistence / transactions ---

    private fun publishLocked() {
        mutableGroups.value = sortedGroups(storedGroups.map { it.toModel() })
        // Preserve append order: timestamps can tie for fast streamed/queued records.
        mutableMessages.value =
            storedMessages
                .map { it.toModel() }
                .groupBy { it.groupId }
        mutableMemberSessions.value = storedSessions.map { it.toModel() }
        val ownedSessionIds = collectOwnedSessionIds()
        if (mutableOwnedSessionIds.value != ownedSessionIds) {
            mutableOwnedSessionIds.value = ownedSessionIds
        }
    }

    private fun sortedGroups(groups: List<BotGroup>): List<BotGroup> =
        groups.sortedWith(
            compareBy<BotGroup> { it.archived }
                .thenByDescending { it.pinned }
                .thenByDescending { it.updatedAtMillis }
                .thenBy { it.name.lowercase() }
                .thenBy { it.id },
        )

    private fun transactLocked(block: () -> Unit) {
        val previousGroups = storedGroups
        val previousMessages = storedMessages
        val previousSessions = storedSessions
        val previousKnownSessionIds = storedKnownSessionIds
        val previousCorruptPending = corruptBackupPending
        val previousError = mutableLoadError.value
        val previousFingerprint = lastObservedFingerprint
        try {
            block()
            persistLocked()
            publishLocked()
        } catch (error: Exception) {
            storedGroups = previousGroups
            storedMessages = previousMessages
            storedSessions = previousSessions
            storedKnownSessionIds = previousKnownSessionIds
            corruptBackupPending = previousCorruptPending
            mutableLoadError.value = previousError
            lastObservedFingerprint = previousFingerprint
            publishLocked()
            throw error
        }
    }

    private fun syncFromDiskIfChangedLocked() {
        val snapshot = readStoreFileLocked()
        if (snapshot.fingerprint == lastObservedFingerprint) return
        lastObservedFingerprint = snapshot.fingerprint
        if (!snapshot.fingerprint.exists && storedGroups.isNotEmpty()) return
        val load = loadStoreLocked(snapshot)
        if (load.corrupt && load.error != null && load.groups.isEmpty() && storedGroups.isNotEmpty()) {
            corruptBackupPending = true
            return
        }
        storedGroups = load.groups
        storedMessages = load.messages
        storedSessions = load.sessions
        storedKnownSessionIds = load.knownSessionIds
        corruptBackupPending = load.corrupt
        mutableLoadError.value = load.error
    }

    private fun persistLocked() {
        if (corruptBackupPending) {
            quarantineCorruptFileLocked()
            corruptBackupPending = false
        }
        val store =
            StoredGroupFile(
                schemaVersion = SCHEMA_VERSION,
                groups = storedGroups,
                messages = storedMessages,
                sessions = storedSessions,
                knownSessionIds = storedKnownSessionIds,
            )
        val encoded = json.encodeToString(store)
        storeDirectory.mkdirs()
        val bytes = encoded.toByteArray(Charsets.UTF_8)
        writeAtomicallyLocked(storeFile, bytes)
        runCatching { writeAtomicallyLocked(backupFile, bytes) }
        lastObservedFingerprint = FileFingerprint(true, bytes.size.toLong(), bytes.contentHashCode())
        mutableLoadError.value = null
    }

    private fun writeAtomicallyLocked(
        target: File,
        bytes: ByteArray,
    ) {
        val staging = File.createTempFile("${target.name}.", ".staged", storeDirectory)
        try {
            staging.writeBytes(bytes)
            try {
                Files.move(
                    staging.toPath(),
                    target.toPath(),
                    StandardCopyOption.ATOMIC_MOVE,
                    StandardCopyOption.REPLACE_EXISTING,
                )
            } catch (_: Exception) {
                Files.move(
                    staging.toPath(),
                    target.toPath(),
                    StandardCopyOption.REPLACE_EXISTING,
                )
            }
        } finally {
            if (staging.exists()) staging.delete()
        }
    }

    private fun quarantineCorruptFileLocked() {
        runCatching {
            if (!storeFile.isFile) return@runCatching
            val base = "${storeFile.name}.corrupt-${clock()}"
            var backup = File(storeDirectory, base)
            var suffix = 1
            while (backup.exists()) {
                backup = File(storeDirectory, "$base-${suffix++}")
            }
            Files.copy(storeFile.toPath(), backup.toPath(), StandardCopyOption.REPLACE_EXISTING)
        }
    }

    private fun readStoreFileLocked(): StoreFileSnapshot {
        if (!storeFile.isFile) {
            return StoreFileSnapshot(rawText = null, fingerprint = FileFingerprint(false, 0L, 0), readError = null)
        }
        return try {
            val bytes = storeFile.readBytes()
            StoreFileSnapshot(
                rawText = bytes.toString(Charsets.UTF_8),
                fingerprint = FileFingerprint(true, bytes.size.toLong(), bytes.contentHashCode()),
                readError = null,
            )
        } catch (error: Exception) {
            StoreFileSnapshot(
                rawText = null,
                fingerprint = FileFingerprint(true, -1L, 0),
                readError = error.javaClass.simpleName,
            )
        }
    }

    private fun loadStoreLocked(snapshot: StoreFileSnapshot): StoredLoad {
        if (!snapshot.fingerprint.exists) {
            val recovered = loadBackupLocked()
            return if (recovered != null) {
                recovered.copy(error = "Bot 群聊数据文件缺失，已从最近备份恢复")
            } else {
                StoredLoad(emptyList(), emptyList(), emptyList(), emptyList(), corrupt = false, error = null)
            }
        }
        val raw = snapshot.rawText
        if (raw == null) {
            return corruptOrBackupLocked(snapshot.readError ?: "IOException", readFailed = true)
        }
        return try {
            val decoded = json.decodeFromString<StoredGroupFile>(raw)
            normalizeStored(decoded)
        } catch (error: Exception) {
            corruptOrBackupLocked(error.javaClass.simpleName, readFailed = false)
        }
    }

    private fun corruptOrBackupLocked(
        reason: String,
        readFailed: Boolean,
    ): StoredLoad {
        val recovered = loadBackupLocked()
        if (recovered != null) {
            return StoredLoad(
                groups = recovered.groups,
                messages = recovered.messages,
                sessions = recovered.sessions,
                knownSessionIds = recovered.knownSessionIds,
                corrupt = true,
                error = "Bot 群聊数据文件损坏，已从最近备份恢复：$reason",
            )
        }
        val detail = if (readFailed) "，且无法读取原文件" else "，已保留原文件备份"
        return StoredLoad(
            groups = emptyList(),
            messages = emptyList(),
            sessions = emptyList(),
            knownSessionIds = emptyList(),
            corrupt = true,
            error = "Bot 群聊数据文件损坏$detail：$reason",
        )
    }

    private fun loadBackupLocked(): StoredLoad? {
        if (!backupFile.isFile) return null
        return runCatching {
            val decoded = json.decodeFromString<StoredGroupFile>(backupFile.readText(Charsets.UTF_8))
            normalizeStored(decoded)
        }.getOrNull()
    }

    private fun normalizeStored(decoded: StoredGroupFile): StoredLoad {
        val seenGroupIds = mutableSetOf<String>()
        val groups =
            decoded.groups.mapNotNull { stored ->
                val id = stored.id.trim()
                val name = stored.name.trim()
                if (id.isEmpty() || id.length > MAX_ID_CHARS || name.isEmpty()) return@mapNotNull null
                if (!seenGroupIds.add(id)) return@mapNotNull null
                val members =
                    stored.memberBotIds
                        .map { it.trim() }
                        .filter { it.isNotEmpty() && it.length <= MAX_ID_CHARS }
                        .distinct()
                        .filter { botExists(it) }
                        .take(BotGroupOrchestration.MAX_MEMBERS)
                if (members.size < BotGroupOrchestration.MIN_MEMBERS) return@mapNotNull null
                val orchestration =
                    sanitizeOrchestration(
                        BotGroupOrchestration(
                            mode =
                                runCatching { BotGroupExecutionMode.valueOf(stored.orchestration.mode) }
                                    .getOrDefault(BotGroupExecutionMode.PARALLEL),
                            coordinatorBotId = stored.orchestration.coordinatorBotId,
                            turnTimeoutMillis = stored.orchestration.turnTimeoutMillis,
                        ),
                        members,
                    )
                stored.copy(
                    id = id,
                    name = sanitizeText(name, MAX_GROUP_NAME_CHARS),
                    memberBotIds = members,
                    orchestration = StoredBotGroupOrchestration.from(orchestration),
                    createdAtMillis = stored.createdAtMillis.coerceAtLeast(0L),
                    updatedAtMillis = stored.updatedAtMillis.coerceAtLeast(0L),
                )
            }
        val validGroups = groups.associateBy { it.id }
        val validGroupIds = validGroups.keys

        val seenMessageIds = mutableSetOf<String>()
        val normalizedMessages =
            decoded.messages
                .mapNotNull { stored ->
                    val id = stored.id.trim()
                    val groupId = stored.groupId.trim()
                    if (id.isEmpty() || id.length > MAX_ID_CHARS || groupId !in validGroupIds) return@mapNotNull null
                    if (!seenMessageIds.add("$groupId:$id")) return@mapNotNull null
                    val role =
                        runCatching { BotGroupMessageRole.valueOf(stored.role) }
                            .getOrNull() ?: BotGroupMessageRole.SYSTEM
                    val rawStatus =
                        runCatching { BotGroupMessageStatus.valueOf(stored.status) }
                            .getOrNull() ?: BotGroupMessageStatus.FAILED
                    val interrupted =
                        rawStatus == BotGroupMessageStatus.QUEUED ||
                            rawStatus == BotGroupMessageStatus.RUNNING ||
                            rawStatus == BotGroupMessageStatus.PENDING_APPROVAL
                    val status = if (interrupted) BotGroupMessageStatus.FAILED else rawStatus
                    val turnRole =
                        runCatching { BotGroupTurnRole.valueOf(stored.turnRole) }
                            .getOrDefault(BotGroupTurnRole.DIRECT)
                    val error =
                        if (interrupted) {
                            val base =
                                if (rawStatus == BotGroupMessageStatus.PENDING_APPROVAL) {
                                    "应用已重启，待批准任务已中断，可重试"
                                } else {
                                    "应用已重启，任务已中断，可重试"
                                }
                            val existing =
                                stored.error?.trim()?.takeIf { it.isNotEmpty() }?.let { sanitizeText(it, MAX_ERROR_CHARS - base.length - 4) }
                            if (existing == null) {
                                base
                            } else {
                                sanitizeText("$base（$existing）", MAX_ERROR_CHARS)
                            }
                        } else {
                            stored.error?.trim()?.takeIf { it.isNotEmpty() }?.let { sanitizeText(it, MAX_ERROR_CHARS) }
                        }
                    val clean =
                        sanitizeMessage(
                            BotGroupMessage(
                                id = id,
                                groupId = groupId,
                                taskId = stored.taskId.trim().take(MAX_ID_CHARS).ifBlank { id },
                                timestampMillis = stored.timestampMillis.coerceAtLeast(0L),
                                role = role,
                                status = status,
                                senderBotId = stored.senderBotId,
                                senderName = stored.senderName,
                                senderRole = stored.senderRole,
                                senderAgent = stored.senderAgent,
                                senderModel = stored.senderModel,
                                text = stored.text,
                                error = error,
                                round = stored.round,
                                turnRole = turnRole,
                                mentions = stored.mentions,
                                broadcast = stored.broadcast,
                                replyToMessageId = stored.replyToMessageId,
                                replyToBotId = stored.replyToBotId,
                                sessionId = stored.sessionId,
                                runtimeId = stored.runtimeId,
                                durationMillis = stored.durationMillis,
                                toolSummary =
                                    stored.toolSummary.map { tool ->
                                        BotGroupToolSummary(
                                            name = tool.name,
                                            status = tool.status,
                                            title = tool.title,
                                        )
                                    },
                                attachments =
                                    stored.attachments.map { attachment ->
                                        BotGroupAttachment(
                                            filename = attachment.filename,
                                            mime = attachment.mime,
                                            workspacePath = attachment.workspacePath,
                                        )
                                    },
                                updatedAtMillis = stored.updatedAtMillis.coerceAtLeast(stored.timestampMillis.coerceAtLeast(0L)),
                            ),
                            validGroupIds = null,
                        )
                    clean.toStored()
                }
                .toList()

        // Strict per-group history cap: keep the newest entries.
        val cappedMessages =
            normalizedMessages
                .groupBy { it.groupId }
                .flatMap { (_, messages) ->
                    val sorted = messages.sortedBy { it.timestampMillis }
                    if (sorted.size > maxMessagesPerGroup) sorted.takeLast(maxMessagesPerGroup) else sorted
                }

        val sessionByKey = linkedMapOf<Pair<String, String>, StoredBotMemberSession>()
        decoded.sessions.forEach { stored ->
            val groupId = stored.groupId.trim()
            val botId = stored.botId.trim()
            val runtimeId = stored.runtimeId.trim()
            val sessionId = stored.sessionId.trim()
            val group = validGroups[groupId] ?: return@forEach
            if (botId !in group.memberBotIds || runtimeId.isEmpty() || sessionId.isEmpty()) return@forEach
            val clean =
                stored.copy(
                    groupId = groupId,
                    botId = botId,
                    runtimeId = runtimeId.take(MAX_SESSION_FIELD_CHARS),
                    sessionId = sessionId.take(MAX_SESSION_FIELD_CHARS),
                    workspacePath = stored.workspacePath.trim().take(MAX_WORKSPACE_CHARS),
                    title = stored.title.trim().take(MAX_LABEL_CHARS),
                    updatedAtMillis = stored.updatedAtMillis.coerceAtLeast(0L),
                )
            val key = groupId to botId
            val existing = sessionByKey[key]
            if (existing == null || clean.updatedAtMillis >= existing.updatedAtMillis) {
                sessionByKey[key] = clean
            }
        }

        val knownSessionIds =
            buildList {
                    addAll(decoded.knownSessionIds)
                    decoded.messages.forEach { add(it.sessionId) }
                    decoded.sessions.forEach { add(it.sessionId) }
                    cappedMessages.forEach { add(it.sessionId) }
                    sessionByKey.values.forEach { add(it.sessionId) }
                }
                .mapNotNull { it?.trim()?.takeIf { value -> value.isNotEmpty() } }
                .distinct()
                .takeLast(MAX_TRACKED_SESSION_IDS)

        return StoredLoad(
            groups = groups,
            messages = cappedMessages,
            sessions = sessionByKey.values.toList(),
            knownSessionIds = knownSessionIds,
            corrupt = false,
            error = null,
        )
    }

    private fun BotGroup.toStored(): StoredBotGroup =
        StoredBotGroup(
            id = id,
            name = name,
            memberBotIds = memberBotIds,
            orchestration = StoredBotGroupOrchestration.from(orchestration),
            pinned = pinned,
            archived = archived,
            createdAtMillis = createdAtMillis,
            updatedAtMillis = updatedAtMillis,
        )

    private fun StoredBotGroup.toModel(): BotGroup {
        val members = memberBotIds
        return BotGroup(
            id = id,
            name = name,
            memberBotIds = members,
            orchestration = sanitizeOrchestration(orchestration.toModel(), members),
            pinned = pinned,
            archived = archived,
            createdAtMillis = createdAtMillis,
            updatedAtMillis = updatedAtMillis,
        )
    }

    private fun BotGroupOrchestration.toStored(): StoredBotGroupOrchestration = StoredBotGroupOrchestration.from(this)

    private fun StoredBotGroupOrchestration.toModel(): BotGroupOrchestration =
        BotGroupOrchestration(
            mode = runCatching { BotGroupExecutionMode.valueOf(mode) }.getOrDefault(BotGroupExecutionMode.PARALLEL),
            coordinatorBotId = coordinatorBotId,
            turnTimeoutMillis = turnTimeoutMillis,
        )

    private fun BotGroupMessage.toStored(): StoredBotGroupMessage =
        StoredBotGroupMessage(
            id = id,
            groupId = groupId,
            taskId = taskId,
            timestampMillis = timestampMillis,
            role = role.name,
            status = status.name,
            senderBotId = senderBotId,
            senderName = senderName,
            senderRole = senderRole,
            senderAgent = senderAgent,
            senderModel = senderModel,
            text = text,
            error = error,
            round = round,
            turnRole = turnRole.name,
            mentions = mentions,
            broadcast = broadcast,
            replyToMessageId = replyToMessageId,
            replyToBotId = replyToBotId,
            sessionId = sessionId,
            runtimeId = runtimeId,
            durationMillis = durationMillis,
            toolSummary =
                toolSummary.map { tool ->
                    StoredBotGroupToolSummary(name = tool.name, status = tool.status, title = tool.title)
                },
            attachments =
                attachments.map { attachment ->
                    StoredBotGroupAttachment(
                        filename = attachment.filename,
                        mime = attachment.mime,
                        workspacePath = attachment.workspacePath,
                    )
                },
            updatedAtMillis = updatedAtMillis,
        )

    private fun StoredBotGroupMessage.toModel(): BotGroupMessage =
        BotGroupMessage(
            id = id,
            groupId = groupId,
            taskId = taskId,
            timestampMillis = timestampMillis,
            role = runCatching { BotGroupMessageRole.valueOf(role) }.getOrDefault(BotGroupMessageRole.SYSTEM),
            status = runCatching { BotGroupMessageStatus.valueOf(status) }.getOrDefault(BotGroupMessageStatus.FAILED),
            senderBotId = senderBotId,
            senderName = senderName,
            senderRole = senderRole,
            senderAgent = senderAgent,
            senderModel = senderModel,
            text = text,
            error = error,
            round = round,
            turnRole = runCatching { BotGroupTurnRole.valueOf(turnRole) }.getOrDefault(BotGroupTurnRole.DIRECT),
            mentions = mentions,
            broadcast = broadcast,
            replyToMessageId = replyToMessageId,
            replyToBotId = replyToBotId,
            sessionId = sessionId,
            runtimeId = runtimeId,
            durationMillis = durationMillis,
            toolSummary = toolSummary.map { BotGroupToolSummary(it.name, it.status, it.title) },
            attachments = attachments.map { BotGroupAttachment(it.filename, it.mime, it.workspacePath) },
            updatedAtMillis = updatedAtMillis,
        )

    private fun BotGroupMemberSession.toStored(): StoredBotMemberSession =
        StoredBotMemberSession(
            groupId = groupId,
            botId = botId,
            runtimeId = runtimeId,
            sessionId = sessionId,
            workspacePath = workspacePath,
            title = title,
            updatedAtMillis = updatedAtMillis,
        )

    private fun StoredBotMemberSession.toModel(): BotGroupMemberSession =
        BotGroupMemberSession(
            groupId = groupId,
            botId = botId,
            runtimeId = runtimeId,
            sessionId = sessionId,
            workspacePath = workspacePath,
            title = title,
            updatedAtMillis = updatedAtMillis,
        )

    private fun distinctNonBlank(values: List<String>): List<String> =
        values.map { it.trim() }.filter { it.isNotEmpty() }.distinct()

    private data class FileFingerprint(
        val exists: Boolean,
        val length: Long,
        val hash: Int,
    )

    private data class StoreFileSnapshot(
        val rawText: String?,
        val fingerprint: FileFingerprint,
        val readError: String?,
    )

    private data class BootState(
        val load: StoredLoad,
        val fingerprint: FileFingerprint,
    )

    private data class StoredLoad(
        val groups: List<StoredBotGroup>,
        val messages: List<StoredBotGroupMessage>,
        val sessions: List<StoredBotMemberSession>,
        val knownSessionIds: List<String>,
        val corrupt: Boolean,
        val error: String?,
    )

    @Serializable
    private data class StoredGroupFile(
        val schemaVersion: Int = SCHEMA_VERSION,
        val groups: List<StoredBotGroup> = emptyList(),
        val messages: List<StoredBotGroupMessage> = emptyList(),
        val sessions: List<StoredBotMemberSession> = emptyList(),
        /** Tombstone ids for Home-sidebar filtering even after groups/members/history are deleted. */
        val knownSessionIds: List<String> = emptyList(),
    )

    @Serializable
    private data class StoredBotGroup(
        val id: String,
        val name: String,
        val memberBotIds: List<String> = emptyList(),
        val orchestration: StoredBotGroupOrchestration = StoredBotGroupOrchestration(),
        val pinned: Boolean = false,
        val archived: Boolean = false,
        val createdAtMillis: Long = 0L,
        val updatedAtMillis: Long = 0L,
    )

    @Serializable
    private data class StoredBotGroupOrchestration(
        val mode: String = BotGroupExecutionMode.PARALLEL.name,
        val coordinatorBotId: String? = null,
        val turnTimeoutMillis: Long = BotGroupOrchestration.DEFAULT_TURN_TIMEOUT_MILLIS,
    ) {
        companion object {
            fun from(orchestration: BotGroupOrchestration): StoredBotGroupOrchestration =
                StoredBotGroupOrchestration(
                    mode = orchestration.mode.name,
                    coordinatorBotId = orchestration.coordinatorBotId,
                    turnTimeoutMillis = orchestration.turnTimeoutMillis,
                )
        }
    }

    @Serializable
    private data class StoredBotGroupToolSummary(
        val name: String,
        val status: String = "completed",
        val title: String? = null,
    )

    @Serializable
    private data class StoredBotGroupAttachment(
        val filename: String,
        val mime: String = "",
        val workspacePath: String? = null,
    )

    @Serializable
    private data class StoredBotGroupMessage(
        val id: String,
        val groupId: String,
        val taskId: String,
        val timestampMillis: Long = 0L,
        val role: String = BotGroupMessageRole.SYSTEM.name,
        val status: String = BotGroupMessageStatus.COMPLETED.name,
        val senderBotId: String? = null,
        val senderName: String? = null,
        val senderRole: String? = null,
        val senderAgent: String? = null,
        val senderModel: String? = null,
        val text: String = "",
        val error: String? = null,
        val round: Int = 0,
        val turnRole: String = BotGroupTurnRole.DIRECT.name,
        val mentions: List<String> = emptyList(),
        val broadcast: Boolean = false,
        val replyToMessageId: String? = null,
        val replyToBotId: String? = null,
        val sessionId: String? = null,
        val runtimeId: String? = null,
        val durationMillis: Long? = null,
        val toolSummary: List<StoredBotGroupToolSummary> = emptyList(),
        val attachments: List<StoredBotGroupAttachment> = emptyList(),
        val updatedAtMillis: Long = timestampMillis,
    )

    @Serializable
    private data class StoredBotMemberSession(
        val groupId: String,
        val botId: String,
        val runtimeId: String,
        val sessionId: String,
        val workspacePath: String = "",
        val title: String = "",
        val updatedAtMillis: Long = 0L,
    )

    companion object {
        const val SCHEMA_VERSION = 1
        const val MAX_GROUPS = 100
        const val MAX_GROUP_NAME_CHARS = 60
        const val MAX_ID_CHARS = 128
        const val MAX_LABEL_CHARS = 160
        const val MAX_STATUS_CHARS = 40
        const val MAX_SESSION_FIELD_CHARS = 200
        const val MAX_WORKSPACE_CHARS = 512
        const val MAX_MESSAGES_PER_GROUP = 500
        const val MAX_MESSAGE_CHARS = 16_000
        const val MAX_ERROR_CHARS = 1_000
        private const val MAX_TRACKED_SESSION_IDS = 5_000
        const val MAX_MENTIONS = 16
        const val MAX_TOOL_SUMMARIES = 24
        const val MAX_TOOL_NAME_CHARS = 80
        const val MAX_TOOL_TITLE_CHARS = 160
        const val MAX_ATTACHMENTS = 8
        const val MAX_ATTACHMENT_NAME_CHARS = 200
        const val MAX_ATTACHMENT_MIME_CHARS = 100
        const val TRUNCATION_SUFFIX = "…[truncated]"

        private val sharedLocks = ConcurrentHashMap<String, ReentrantLock>()

        private fun fileKey(file: File): String =
            runCatching { file.canonicalPath }.getOrElse { file.absolutePath }
    }
}
