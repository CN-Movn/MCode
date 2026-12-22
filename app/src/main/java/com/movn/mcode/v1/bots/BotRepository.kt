package com.movn.mcode.v1.bots

import android.content.Context
import com.movn.mcode.core.model.AgentKind
import com.movn.mcode.core.model.Bot
import com.movn.mcode.core.model.BotAvatar
import com.movn.mcode.core.model.BotConversationMeta
import com.movn.mcode.core.model.DEFAULT_BOT_AVATAR_COLOR
import com.movn.mcode.core.model.DEFAULT_BOT_MASCOT_ID
import com.movn.mcode.core.model.BotMemory
import com.movn.mcode.core.model.BotMemoryRevision
import com.movn.mcode.core.model.BotMemorySource
import com.movn.mcode.core.model.ConversationId
import com.movn.mcode.core.model.ModelSelection
import com.movn.mcode.core.model.canonicalBotAvatarColor
import com.movn.mcode.core.model.canonicalBotMascotId
import com.movn.mcode.core.model.normalizeBotOutfitId
import com.movn.mcode.core.model.normalized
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
 * Durable, local-first storage for MCode Bots.
 *
 * All Bot data lives in app-private storage under `files/bots/bots.json` and is written through a
 * staged temp file + atomic rename. Runtime conversations themselves remain in the runtime backend;
 * this repository stores their Bot linkage, identity, memory revisions and last conversation so
 * reopening a Bot after a process restart can restore its workspace and resume history.
 */
class BotRepository(
    private val storeFile: File,
    private val clock: () -> Long = System::currentTimeMillis,
    private val idGenerator: () -> String = { UUID.randomUUID().toString() },
) {
    constructor(context: Context) : this(File(context.filesDir, "bots/bots.json"))

    private val json =
        Json {
            ignoreUnknownKeys = true
            encodeDefaults = true
            prettyPrint = true
        }
    private val storeDirectory = storeFile.parentFile ?: File(".")
    private val backupFile = File(storeDirectory, "bots.json.bak")

    // Repositories normally live for the whole process, but tests, previews and future secondary
    // repositories can point two instances at the same file. A path-scoped lock serialises every
    // read-modify-write across them so one instance can never stage a temp file or publish a
    // snapshot at the same time as another.
    private val lock = sharedLocks.computeIfAbsent(fileKey(storeFile)) { ReentrantLock() }
    private val boot: BootState =
        lock.withLock {
            val snapshot = readStoreFileLocked()
            val load = loadStoreLocked(snapshot)
            BootState(load = load, fingerprint = snapshot.fingerprint)
        }
    private var storedBots: List<StoredBot> = boot.load.bots
    private var storedMemories: List<StoredBotMemory> = boot.load.memories
    private var storedConversations: List<StoredBotConversation> = boot.load.conversations
    private var storedKnownConversationIds: List<String> = boot.load.knownConversationIds
    private var corruptBackupPending: Boolean = boot.load.corrupt
    private var lastObservedFingerprint: FileFingerprint? = boot.fingerprint

    private val mutableBots = MutableStateFlow(storedBots.map { it.toModel() }.sortedForDisplay())
    val bots: StateFlow<List<Bot>> = mutableBots.asStateFlow()

    private val mutableMemories =
        MutableStateFlow(
            storedMemories.associate { memory -> memory.botId to memory.toModel() },
        )
    val memories: StateFlow<Map<String, BotMemory>> = mutableMemories.asStateFlow()

    private val mutableConversations = MutableStateFlow(storedConversations.map { it.toModel() })
    val conversations: StateFlow<List<BotConversationMeta>> = mutableConversations.asStateFlow()

    private val mutableOwnedConversationIds = MutableStateFlow(storedKnownConversationIds.toSet())
    /**
     * Every runtime session ever linked to a Bot, including links whose conversation entry or Bot
     * was later removed. The Home sidebar keeps these internal Bot chats hidden even after cleanup.
     */
    val ownedConversationIds: StateFlow<Set<String>> = mutableOwnedConversationIds.asStateFlow()

    private val mutableLoadError = MutableStateFlow(boot.load.error)
    val loadError: StateFlow<String?> = mutableLoadError.asStateFlow()

    fun create(
        name: String,
        role: String = "",
        tagline: String? = null,
        avatar: BotAvatar = BotAvatar(),
        agent: AgentKind,
        modelSelection: ModelSelection? = null,
        systemPrompt: String = "",
        workingDirectory: String,
        memoryEnabled: Boolean = true,
        pinned: Boolean = false,
    ): Bot {
        return lock.withLock {
            syncFromDiskIfChangedLocked()
            val now = clock()
            val normalizedName = name.trim()
            require(normalizedName.isNotEmpty()) { "Bot 名称不能为空" }
            require(normalizedName.length <= MAX_NAME_CHARS) { "Bot 名称不能超过 $MAX_NAME_CHARS 个字符" }
            val normalizedDirectory = workingDirectory.trim()
            require(normalizedDirectory.isNotEmpty()) { "Bot 工作目录不能为空" }
            val bot =
                Bot(
                    id = idGenerator(),
                    name = normalizedName,
                    role = role.trim().take(MAX_ROLE_CHARS),
                    avatar = avatar.normalized(),
                    tagline = tagline?.trim()?.takeIf { it.isNotEmpty() }?.take(MAX_TAGLINE_CHARS),
                    agent = agent,
                    modelSelection = modelSelection,
                    systemPrompt = systemPrompt.trim().take(MAX_SYSTEM_PROMPT_CHARS),
                    workingDirectory = normalizedDirectory,
                    memoryEnabled = memoryEnabled,
                    pinned = pinned,
                    sortOrder = (storedBots.maxOfOrNull { it.sortOrder } ?: -1) + 1,
                    createdAtMillis = now,
                    updatedAtMillis = now,
                )
            val memory =
                StoredBotMemory(
                    botId = bot.id,
                    content = "",
                    updatedAtMillis = now,
                    revisions =
                        listOf(
                            StoredBotMemoryRevision(
                                id = idGenerator(),
                                content = "",
                                source = BotMemorySource.CREATED.name,
                                createdAtMillis = now,
                                parentId = null,
                            ),
                        ),
                )
            transactLocked {
                storedBots = storedBots + bot.toStored()
                storedMemories = storedMemories + memory
            }
            bot
        }
    }

    /**
     * Updates the user-editable profile of an existing Bot.
     *
     * Repository-owned state - conversation linkage, pinned/archived flags, ordering and creation
     * time - is preserved from the stored record. A stale editor snapshot or a concurrent scheduler
     * run therefore cannot roll back a conversation pointer that was linked after the editor loaded.
     */
    fun update(bot: Bot): Bot? =
        lock.withLock {
            syncFromDiskIfChangedLocked()
            val index = storedBots.indexOfFirst { it.id == bot.id }
            if (index < 0) return null
            val normalizedName = bot.name.trim()
            require(normalizedName.isNotEmpty()) { "Bot 名称不能为空" }
            require(normalizedName.length <= MAX_NAME_CHARS) { "Bot 名称不能超过 $MAX_NAME_CHARS 个字符" }
            val normalizedDirectory = bot.workingDirectory.trim()
            require(normalizedDirectory.isNotEmpty()) { "Bot 工作目录不能为空" }
            val existing = storedBots[index]
            val updatedStored =
                bot.toStored().copy(
                    name = normalizedName,
                    role = bot.role.trim().take(MAX_ROLE_CHARS),
                    tagline = bot.tagline?.trim()?.takeIf { it.isNotEmpty() }?.take(MAX_TAGLINE_CHARS),
                    systemPrompt = bot.systemPrompt.trim().take(MAX_SYSTEM_PROMPT_CHARS),
                    workingDirectory = normalizedDirectory,
                    pinned = existing.pinned,
                    sortOrder = existing.sortOrder,
                    archived = existing.archived,
                    lastConversationId = existing.lastConversationId,
                    lastRuntimeId = existing.lastRuntimeId,
                    lastConversationTitle = existing.lastConversationTitle,
                    createdAtMillis = existing.createdAtMillis,
                    updatedAtMillis = clock(),
                )
            transactLocked {
                storedBots = storedBots.toMutableList().also { it[index] = updatedStored }
            }
            updatedStored.toModel()
        }

    fun delete(id: String): Boolean =
        lock.withLock {
            syncFromDiskIfChangedLocked()
            if (storedBots.none { it.id == id }) return false
            transactLocked {
                storedBots = storedBots.filterNot { it.id == id }
                storedMemories = storedMemories.filterNot { it.botId == id }
                storedConversations = storedConversations.filterNot { it.botId == id }
            }
            true
        }

    fun blob(id: String): Bot? = lock.withLock { storedBots.firstOrNull { it.id == id }?.toModel() }

    fun setPinned(id: String, pinned: Boolean): Boolean = mutateBot(id) { it.copy(pinned = pinned) }

    fun setArchived(id: String, archived: Boolean): Boolean = mutateBot(id) { it.copy(archived = archived) }

    /** Persists explicit ordering for the provided ids; other Bots keep relative order after them. */
    fun reorder(orderedIds: List<String>): Boolean =
        lock.withLock {
            syncFromDiskIfChangedLocked()
            val order = orderedIds.distinct()
            val present = order.filter { id -> storedBots.any { it.id == id } }
            if (present.isEmpty()) return false
            val rest = storedBots.map { it.id }.filterNot { it in present }
            val byId = storedBots.associateBy { it.id }
            transactLocked {
                storedBots =
                    (present + rest).mapIndexed { index, id ->
                        val bot = byId.getValue(id)
                        if (bot.sortOrder == index) bot else bot.copy(sortOrder = index)
                    }
            }
            true
        }

    fun saveMemory(
        botId: String,
        content: String,
        source: BotMemorySource = BotMemorySource.USER,
        parentRevisionId: String? = null,
    ): BotMemory? =
        lock.withLock {
            syncFromDiskIfChangedLocked()
            if (storedBots.none { it.id == botId }) return null
            val now = clock()
            val normalized = content.trim().take(MAX_MEMORY_CHARS)
            val existing = storedMemories.firstOrNull { it.botId == botId }
            if (existing != null && existing.content == normalized && source == BotMemorySource.USER) {
                return existing.toModel()
            }
            // A revision link may only point at a revision from this Bot's own history.
            val resolvedParent =
                parentRevisionId?.takeIf { id -> existing?.revisions?.any { it.id == id } == true }
                    ?: existing?.revisions?.lastOrNull()?.id
            val revision =
                StoredBotMemoryRevision(
                    id = idGenerator(),
                    content = normalized,
                    source = source.name,
                    createdAtMillis = now,
                    parentId = resolvedParent,
                )
            val updatedMemory =
                StoredBotMemory(
                    botId = botId,
                    content = normalized,
                    updatedAtMillis = now,
                    revisions = ((existing?.revisions.orEmpty() + revision).takeLast(MAX_MEMORY_REVISIONS)),
                )
            transactLocked {
                storedMemories =
                    storedMemories.filterNot { it.botId == botId } + updatedMemory
                mutateBotLocked(botId) { it.copy(updatedAtMillis = now) }
            }
            updatedMemory.toModel()
        }

    fun restoreMemoryRevision(botId: String, revisionId: String): BotMemory? =
        lock.withLock {
            syncFromDiskIfChangedLocked()
            val memory = storedMemories.firstOrNull { it.botId == botId } ?: return null
            val revision = memory.revisions.firstOrNull { it.id == revisionId } ?: return null
            saveMemory(
                botId = botId,
                content = revision.content,
                source = BotMemorySource.RESTORED,
                parentRevisionId = revision.id,
            )
        }

    /**
     * Associates a runtime session with a Bot and remembers it as the Bot's latest conversation.
     * Idempotent so repeated state observations do not duplicate conversation links.
     */
    fun linkConversation(
        botId: String,
        conversationId: String,
        runtimeId: String,
        workspacePath: String,
        title: String? = null,
        lastMessagePreview: String? = null,
    ): BotConversationMeta? =
        lock.withLock {
            syncFromDiskIfChangedLocked()
            if (storedBots.none { it.id == botId }) return null
            val normalizedConversationId = conversationId.trim()
            if (normalizedConversationId.isEmpty()) return null
            // A runtime session carries only one Bot's injected identity/history. Reject a link
            // that would attach a session already owned by another Bot on the same/unknown
            // runtime, so a stale route observation cannot leak one Bot's transcript into another.
            val conflictingOwner =
                storedConversations.firstOrNull { existing ->
                    existing.botId != botId &&
                        existing.conversationId == normalizedConversationId &&
                        (
                            runtimeId.isBlank() ||
                                existing.runtimeId.isBlank() ||
                                existing.runtimeId == runtimeId
                        )
                }
            if (conflictingOwner != null) return null
            val now = clock()
            val existing =
                storedConversations.firstOrNull {
                    it.botId == botId && it.conversationId == normalizedConversationId
                }
            val resolvedTitle =
                title?.trim()?.takeIf { it.isNotEmpty() }
                    ?: existing?.title?.takeIf { it.isNotBlank() }
                    ?: "Bot 会话"
            val updated =
                StoredBotConversation(
                    botId = botId,
                    conversationId = normalizedConversationId,
                    title = resolvedTitle.take(MAX_CONVERSATION_TITLE_CHARS),
                    runtimeId = runtimeId,
                    workspacePath = workspacePath.ifBlank { existing?.workspacePath.orEmpty() },
                    lastMessagePreview =
                        lastMessagePreview?.trim()?.takeIf { it.isNotEmpty() }
                            ?.take(MAX_CONVERSATION_PREVIEW_CHARS)
                            ?: existing?.lastMessagePreview,
                    pinned = existing?.pinned ?: false,
                    archived = existing?.archived ?: false,
                    createdAtMillis = existing?.createdAtMillis ?: now,
                    updatedAtMillis = now,
                )
            transactLocked {
                rememberKnownConversationIdLocked(normalizedConversationId)
                storedConversations =
                    storedConversations.filterNot {
                        it.botId == botId && it.conversationId == normalizedConversationId
                    } + updated
                storedBots =
                    storedBots.map { stored ->
                        if (stored.id == botId) {
                            stored.copy(
                                lastConversationId = normalizedConversationId,
                                lastRuntimeId = runtimeId,
                                lastConversationTitle = updated.title,
                                updatedAtMillis = now,
                            )
                        } else {
                            stored
                        }
                    }
            }
            updated.toModel()
        }

    fun removeConversation(botId: String, conversationId: String): Boolean =
        lock.withLock {
            syncFromDiskIfChangedLocked()
            val targetId = conversationId.trim()
            val before = storedConversations.size
            val remainingBefore = storedConversations.filterNot { it.botId == botId && it.conversationId == targetId }
            if (remainingBefore.size == before) return false
            val remaining =
                remainingBefore
                    .filter { it.botId == botId }
                    .maxWithOrNull(
                        compareBy<StoredBotConversation> { it.updatedAtMillis }
                            .thenBy { it.createdAtMillis }
                            .thenBy { it.conversationId },
                    )
            transactLocked {
                storedConversations = remainingBefore
                storedBots =
                    storedBots.map { stored ->
                        if (stored.id == botId && stored.lastConversationId == targetId) {
                            stored.copy(
                                lastConversationId = remaining?.conversationId,
                                lastRuntimeId = remaining?.runtimeId,
                                lastConversationTitle = remaining?.title,
                                updatedAtMillis = clock(),
                            )
                        } else {
                            stored
                        }
                    }
            }
            true
        }

    fun memory(botId: String): BotMemory? = mutableMemories.value[botId]

    fun conversationsFor(botId: String): List<BotConversationMeta> =
        mutableConversations.value.filter { it.botId == botId }.sortedByDescending { it.updatedAtMillis }

    /**
     * Resolves which Bot owns a runtime session for notification deep links and recovery paths.
     * When [runtimeId] is supplied, a link on that runtime wins; otherwise any matching link wins.
     */
    fun botIdForConversation(
        conversationId: String,
        runtimeId: String? = null,
    ): String? =
        lock.withLock {
            val normalizedConversationId = conversationId.trim()
            if (normalizedConversationId.isEmpty()) return null
            val matches = storedConversations.filter { it.conversationId == normalizedConversationId }
            val normalizedRuntime = runtimeId?.trim().orEmpty()
            val exact =
                if (normalizedRuntime.isEmpty()) {
                    null
                } else {
                    matches.firstOrNull { it.runtimeId == normalizedRuntime }
                }
            (exact ?: matches.firstOrNull())?.botId
        }

    fun reloadFromDisk() {
        lock.withLock {
            val snapshot = readStoreFileLocked()
            val store = loadStoreLocked(snapshot)
            storedBots = store.bots
            storedMemories = store.memories
            storedConversations = store.conversations
            storedKnownConversationIds = store.knownConversationIds
            corruptBackupPending = store.corrupt
            lastObservedFingerprint = snapshot.fingerprint
            mutableLoadError.value = store.error
            publishLocked()
        }
    }

    private fun mutateBot(id: String, transform: (StoredBot) -> StoredBot): Boolean =
        lock.withLock {
            syncFromDiskIfChangedLocked()
            val index = storedBots.indexOfFirst { it.id == id }
            if (index < 0) return false
            val updated = transform(storedBots[index]).copy(updatedAtMillis = clock())
            transactLocked {
                storedBots = storedBots.toMutableList().also { it[index] = updated }
            }
            true
        }

    private fun mutateBotLocked(id: String, transform: (StoredBot) -> StoredBot) {
        val index = storedBots.indexOfFirst { it.id == id }
        if (index < 0) return
        storedBots =
            storedBots.toMutableList().also { it[index] = transform(storedBots[index]) }
    }

    private fun publishLocked() {
        mutableBots.value = storedBots.map { it.toModel() }.sortedForDisplay()
        mutableMemories.value = storedMemories.associate { it.botId to it.toModel() }
        mutableConversations.value = storedConversations.map { it.toModel() }
        val ownedIds = storedKnownConversationIds.toSet()
        if (mutableOwnedConversationIds.value != ownedIds) {
            mutableOwnedConversationIds.value = ownedIds
        }
    }

    private fun rememberKnownConversationIdLocked(conversationId: String) {
        val normalized = conversationId.trim()
        if (normalized.isEmpty() || normalized in storedKnownConversationIds) return
        storedKnownConversationIds =
            (storedKnownConversationIds + normalized).takeLast(MAX_TRACKED_CONVERSATION_IDS)
    }

    /**
     * Runs a mutation and persists it as one transaction under the file lock. If writing fails the
     * in-memory snapshot is rolled back so UI state never claims a save that never reached disk.
     */
    private fun transactLocked(block: () -> Unit) {
        val previousBots = storedBots
        val previousMemories = storedMemories
        val previousConversations = storedConversations
        val previousKnownConversationIds = storedKnownConversationIds
        val previousCorruptPending = corruptBackupPending
        val previousError = mutableLoadError.value
        val previousFingerprint = lastObservedFingerprint
        try {
            block()
            persistLocked()
            publishLocked()
        } catch (error: Exception) {
            storedBots = previousBots
            storedMemories = previousMemories
            storedConversations = previousConversations
            storedKnownConversationIds = previousKnownConversationIds
            corruptBackupPending = previousCorruptPending
            mutableLoadError.value = previousError
            lastObservedFingerprint = previousFingerprint
            publishLocked()
            throw error
        }
    }

    /**
     * Picks up a newer snapshot written by another repository instance before a read-modify-write,
     * so two instances sharing the same file cannot silently overwrite each other's changes.
     */
    private fun syncFromDiskIfChangedLocked() {
        val snapshot = readStoreFileLocked()
        if (snapshot.fingerprint == lastObservedFingerprint) return
        lastObservedFingerprint = snapshot.fingerprint
        if (!snapshot.fingerprint.exists && storedBots.isNotEmpty()) return
        val load = loadStoreLocked(snapshot)
        if (load.corrupt && load.error != null && load.bots.isEmpty() && storedBots.isNotEmpty()) {
            // The file became unreadable while this instance still holds live data. Keep the live
            // data and quarantine the damaged file on the next successful write.
            corruptBackupPending = true
            return
        }
        storedBots = load.bots
        storedMemories = load.memories
        storedConversations = load.conversations
        storedKnownConversationIds = load.knownConversationIds
        corruptBackupPending = load.corrupt
        mutableLoadError.value = load.error
    }

    private fun persistLocked() {
        if (corruptBackupPending) {
            quarantineCorruptFileLocked()
            corruptBackupPending = false
        }
        val store =
            StoredBotFile(
                schemaVersion = SCHEMA_VERSION,
                bots = storedBots,
                memories = storedMemories,
                conversations = storedConversations,
                knownConversationIds = storedKnownConversationIds,
            )
        val encoded = json.encodeToString(store)
        storeDirectory.mkdirs()
        val bytes = encoded.toByteArray(Charsets.UTF_8)
        writeAtomicallyLocked(storeFile, bytes)
        // Keep a last-known-good backup through its own staged atomic move, so a crash while
        // updating it can never truncate the fallback copy.
        runCatching { writeAtomicallyLocked(backupFile, bytes) }
        lastObservedFingerprint = FileFingerprint(true, bytes.size.toLong(), bytes.contentHashCode())
        mutableLoadError.value = null
    }

    private fun writeAtomicallyLocked(target: File, bytes: ByteArray) {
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
            val base = "bots.json.corrupt-${clock()}"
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
            val raw = bytes.toString(Charsets.UTF_8)
            StoreFileSnapshot(
                rawText = raw,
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
                recovered.copy(error = "Bot 数据文件缺失，已从最近备份恢复")
            } else {
                StoredLoad(emptyList(), emptyList(), emptyList(), emptyList(), corrupt = false, error = null)
            }
        }
        val raw = snapshot.rawText
        if (raw == null) {
            val reason = snapshot.readError ?: "IOException"
            return corruptOrBackupLocked(reason, readFailed = true)
        }
        return try {
            val decoded = json.decodeFromString<StoredBotFile>(raw)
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
                bots = recovered.bots,
                memories = recovered.memories,
                conversations = recovered.conversations,
                knownConversationIds = recovered.knownConversationIds,
                corrupt = true,
                error = "Bot 数据文件损坏，已从最近备份恢复：$reason",
            )
        }
        val detail = if (readFailed) "，且无法读取原文件" else "，已保留原文件备份并加载为空列表"
        return StoredLoad(
            bots = emptyList(),
            memories = emptyList(),
            conversations = emptyList(),
            knownConversationIds = emptyList(),
            corrupt = true,
            error = "Bot 数据文件损坏$detail：$reason",
        )
    }

    private fun loadBackupLocked(): StoredLoad? {
        if (!backupFile.isFile) return null
        return runCatching {
            val decoded = json.decodeFromString<StoredBotFile>(backupFile.readText(Charsets.UTF_8))
            normalizeStored(decoded)
        }.getOrNull()
    }

    private fun normalizeStored(decoded: StoredBotFile): StoredLoad {
        val bots =
            decoded.bots
                .filter { bot -> bot.id.isNotBlank() && bot.name.isNotBlank() }
                .distinctBy { it.id }
        val botIds = bots.mapTo(mutableSetOf()) { it.id }

        val memoriesByBot =
            decoded.memories
                .filter { it.botId in botIds }
                .groupBy { it.botId }
                .mapValues { (_, entries) ->
                    val chosen =
                        entries.maxWithOrNull(
                            compareBy<StoredBotMemory> { it.updatedAtMillis }
                                .thenBy { it.revisions.size },
                        ) ?: entries.last()
                    chosen.copy(
                        revisions =
                            chosen.revisions
                                .filter { it.id.isNotBlank() }
                                .distinctBy { it.id }
                                .takeLast(MAX_MEMORY_REVISIONS),
                    )
                }
        val memories =
            bots.map { bot ->
                memoriesByBot[bot.id]
                    ?: StoredBotMemory(
                        botId = bot.id,
                        content = "",
                        updatedAtMillis = bot.updatedAtMillis,
                        revisions = emptyList(),
                    )
            }

        val conversations =
            decoded.conversations
                .filter { it.botId in botIds && it.conversationId.isNotBlank() }
                .groupBy { it.botId to it.conversationId }
                .values
                .map { entries ->
                    entries.maxWithOrNull(
                        compareBy<StoredBotConversation> { it.updatedAtMillis }
                            .thenBy { it.createdAtMillis }
                            .thenBy { it.conversationId },
                    ) ?: entries.last()
                }
        val conversationsByBot = conversations.groupBy { it.botId }
        val normalizedBots =
            bots.map { bot ->
                val botConversations = conversationsByBot[bot.id].orEmpty()
                val last =
                    bot.lastConversationId?.let { id ->
                        botConversations.firstOrNull { it.conversationId == id }
                    } ?: botConversations.maxWithOrNull(
                        compareBy<StoredBotConversation> { it.updatedAtMillis }
                            .thenBy { it.createdAtMillis }
                            .thenBy { it.conversationId },
                    )
                if (last == null) {
                    if (
                        bot.lastConversationId == null &&
                        bot.lastRuntimeId == null &&
                        bot.lastConversationTitle == null
                    ) {
                        bot
                    } else {
                        bot.copy(
                            lastConversationId = null,
                            lastRuntimeId = null,
                            lastConversationTitle = null,
                        )
                    }
                } else {
                    bot.copy(
                        lastConversationId = last.conversationId,
                        lastRuntimeId = last.runtimeId,
                        lastConversationTitle = last.title,
                    )
                }
            }
        val knownConversationIds =
            buildList {
                    addAll(decoded.knownConversationIds)
                    decoded.conversations.forEach { add(it.conversationId) }
                    normalizedBots.forEach { bot -> bot.lastConversationId?.let(::add) }
                }
                .map { it.trim() }
                .filter { it.isNotEmpty() }
                .distinct()
                .takeLast(MAX_TRACKED_CONVERSATION_IDS)
        return StoredLoad(
            normalizedBots,
            memories,
            conversations,
            knownConversationIds,
            corrupt = false,
            error = null,
        )
    }

    private fun StoredBot.toModel(): Bot =
        Bot(
            id = id,
            name = name,
            role = role,
            avatar =
                BotAvatar(
                    iconId = canonicalBotMascotId(avatarIconId),
                    colorId = canonicalBotAvatarColor(avatarColorId),
                    customImageRelativePath = avatarImagePath,
                    outfitId = normalizeBotOutfitId(avatarOutfitId),
                ),
            tagline = tagline,
            agent = AgentKind.fromId(agent) ?: AgentKind.OPENCODE,
            modelSelection =
                if (
                    providerId == null && modelId == null && reasoningEffortId == null &&
                    fastMode == null && accountId == null && subagentId == null
                ) {
                    null
                } else {
                    ModelSelection(
                        accountId = accountId,
                        providerId = providerId,
                        modelId = modelId,
                        reasoningEffortId = reasoningEffortId,
                        fastMode = fastMode,
                        agentId = subagentId,
                    )
                },
            systemPrompt = systemPrompt,
            workingDirectory = workingDirectory,
            memoryEnabled = memoryEnabled,
            pinned = pinned,
            sortOrder = sortOrder,
            lastConversationId = lastConversationId?.takeIf { it.isNotBlank() }?.let(::ConversationId),
            lastRuntimeId = lastRuntimeId,
            lastConversationTitle = lastConversationTitle,
            archived = archived,
            createdAtMillis = createdAtMillis,
            updatedAtMillis = updatedAtMillis,
        )

    private fun Bot.toStored(): StoredBot =
        StoredBot(
            id = id,
            name = name,
            role = role,
            tagline = tagline,
            avatarIconId = canonicalBotMascotId(avatar.iconId),
            avatarColorId = canonicalBotAvatarColor(avatar.colorId),
            avatarImagePath = avatar.customImageRelativePath,
            avatarOutfitId = normalizeBotOutfitId(avatar.outfitId),
            agent = agent.id,
            providerId = modelSelection?.providerId,
            modelId = modelSelection?.modelId,
            reasoningEffortId = modelSelection?.reasoningEffortId,
            fastMode = modelSelection?.fastMode,
            accountId = modelSelection?.accountId,
            subagentId = modelSelection?.agentId,
            systemPrompt = systemPrompt,
            workingDirectory = workingDirectory,
            memoryEnabled = memoryEnabled,
            pinned = pinned,
            sortOrder = sortOrder,
            archived = archived,
            lastConversationId = lastConversationId?.value,
            lastRuntimeId = lastRuntimeId,
            lastConversationTitle = lastConversationTitle,
            createdAtMillis = createdAtMillis,
            updatedAtMillis = updatedAtMillis,
        )

    private fun StoredBotMemory.toModel(): BotMemory =
        BotMemory(
            botId = botId,
            content = content,
            updatedAtMillis = updatedAtMillis,
            revisions =
                revisions.map { revision ->
                    BotMemoryRevision(
                        id = revision.id,
                        botId = botId,
                        content = revision.content,
                        source =
                            runCatching { BotMemorySource.valueOf(revision.source) }
                                .getOrDefault(BotMemorySource.USER),
                        createdAtMillis = revision.createdAtMillis,
                        parentId = revision.parentId,
                    )
                },
        )

    private fun StoredBotConversation.toModel(): BotConversationMeta =
        BotConversationMeta(
            botId = botId,
            conversationId = ConversationId(conversationId),
            title = title,
            runtimeId = runtimeId,
            workspacePath = workspacePath,
            lastMessagePreview = lastMessagePreview,
            pinned = pinned,
            archived = archived,
            createdAtMillis = createdAtMillis,
            updatedAtMillis = updatedAtMillis,
        )

    private fun List<Bot>.sortedForDisplay(): List<Bot> =
        sortedWith(compareBy<Bot> { it.archived }.thenByDescending { it.pinned }.thenBy { it.sortOrder }.thenBy { it.name })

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
        val bots: List<StoredBot>,
        val memories: List<StoredBotMemory>,
        val conversations: List<StoredBotConversation>,
        val knownConversationIds: List<String>,
        val corrupt: Boolean,
        val error: String?,
    )

    @Serializable
    private data class StoredBotFile(
        val schemaVersion: Int = SCHEMA_VERSION,
        val bots: List<StoredBot> = emptyList(),
        val memories: List<StoredBotMemory> = emptyList(),
        val conversations: List<StoredBotConversation> = emptyList(),
        /** Tombstone ids for Home-sidebar filtering even after a Bot/conversation is deleted. */
        val knownConversationIds: List<String> = emptyList(),
    )

    @Serializable
    private data class StoredBot(
        val id: String,
        val name: String,
        val role: String = "",
        val tagline: String? = null,
        val avatarIconId: String = DEFAULT_BOT_MASCOT_ID,
        val avatarColorId: String = DEFAULT_BOT_AVATAR_COLOR,
        val avatarImagePath: String? = null,
        val avatarOutfitId: String? = null,
        val agent: String = "opencode",
        val providerId: String? = null,
        val modelId: String? = null,
        val reasoningEffortId: String? = null,
        val fastMode: Boolean? = null,
        val accountId: String? = null,
        val subagentId: String? = null,
        val systemPrompt: String = "",
        val workingDirectory: String = "",
        val memoryEnabled: Boolean = true,
        val pinned: Boolean = false,
        val sortOrder: Int = 0,
        val archived: Boolean = false,
        val lastConversationId: String? = null,
        val lastRuntimeId: String? = null,
        val lastConversationTitle: String? = null,
        val createdAtMillis: Long = 0L,
        val updatedAtMillis: Long = 0L,
    )

    @Serializable
    private data class StoredBotMemory(
        val botId: String,
        val content: String = "",
        val updatedAtMillis: Long = 0L,
        val revisions: List<StoredBotMemoryRevision> = emptyList(),
    ) {
        fun toModel(): BotMemory =
            BotMemory(
                botId = botId,
                content = content,
                updatedAtMillis = updatedAtMillis,
                revisions =
                    revisions.map { revision ->
                        BotMemoryRevision(
                            id = revision.id,
                            botId = botId,
                            content = revision.content,
                            source =
                                runCatching { BotMemorySource.valueOf(revision.source) }
                                    .getOrDefault(BotMemorySource.USER),
                            createdAtMillis = revision.createdAtMillis,
                            parentId = revision.parentId,
                        )
                    },
            )
    }

    @Serializable
    private data class StoredBotMemoryRevision(
        val id: String,
        val content: String,
        val source: String = BotMemorySource.USER.name,
        val createdAtMillis: Long,
        val parentId: String? = null,
    )

    @Serializable
    private data class StoredBotConversation(
        val botId: String,
        val conversationId: String,
        val title: String = "",
        val runtimeId: String = "",
        val workspacePath: String = "",
        val lastMessagePreview: String? = null,
        val pinned: Boolean = false,
        val archived: Boolean = false,
        val createdAtMillis: Long,
        val updatedAtMillis: Long,
    )

    companion object {
        const val SCHEMA_VERSION = 1
        const val MAX_NAME_CHARS = 60
        const val MAX_ROLE_CHARS = 80
        const val MAX_TAGLINE_CHARS = 140
        const val MAX_SYSTEM_PROMPT_CHARS = 16_000
        const val MAX_MEMORY_CHARS = 32_000
        const val MAX_MEMORY_REVISIONS = 50
        const val MAX_CONVERSATION_TITLE_CHARS = 120
        const val MAX_CONVERSATION_PREVIEW_CHARS = 280
        private const val MAX_TRACKED_CONVERSATION_IDS = 2_000

        private val sharedLocks = ConcurrentHashMap<String, ReentrantLock>()

        private fun fileKey(file: File): String =
            runCatching { file.canonicalPath }.getOrElse { file.absolutePath }
    }
}
