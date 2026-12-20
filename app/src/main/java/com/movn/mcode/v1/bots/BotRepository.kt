package com.movn.mcode.v1.bots

import android.content.Context
import com.movn.mcode.core.model.AgentKind
import com.movn.mcode.core.model.Bot
import com.movn.mcode.core.model.BotAvatar
import com.movn.mcode.core.model.BotConversationMeta
import com.movn.mcode.core.model.BotMemory
import com.movn.mcode.core.model.BotMemoryRevision
import com.movn.mcode.core.model.BotMemorySource
import com.movn.mcode.core.model.ConversationId
import com.movn.mcode.core.model.ModelSelection
import java.io.File
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.util.UUID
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
    private val lock = Any()
    private val storeDirectory = storeFile.parentFile ?: File(".")
    private val backupFile = File(storeDirectory, "bots.json.bak")

    private val initialStore = loadInitialStore()
    private var storedBots: List<StoredBot> = initialStore.bots
    private var storedMemories: List<StoredBotMemory> = initialStore.memories
    private var storedConversations: List<StoredBotConversation> = initialStore.conversations
    private var corruptBackupPending: Boolean = initialStore.corrupt

    private val mutableBots = MutableStateFlow(storedBots.map { it.toModel() }.sortedForDisplay())
    val bots: StateFlow<List<Bot>> = mutableBots.asStateFlow()

    private val mutableMemories =
        MutableStateFlow(
            storedMemories.associate { memory -> memory.botId to memory.toModel() },
        )
    val memories: StateFlow<Map<String, BotMemory>> = mutableMemories.asStateFlow()

    private val mutableConversations = MutableStateFlow(storedConversations.map { it.toModel() })
    val conversations: StateFlow<List<BotConversationMeta>> = mutableConversations.asStateFlow()

    private val mutableLoadError = MutableStateFlow(initialStore.error)
    val loadError: StateFlow<String?> = mutableLoadError.asStateFlow()

    @Synchronized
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
                avatar = avatar,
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
        storedBots = storedBots + bot.toStored()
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
        storedMemories = storedMemories + memory
        persistLocked()
        publishLocked()
        return bot
    }

    @Synchronized
    fun update(bot: Bot): Bot? {
        val index = storedBots.indexOfFirst { it.id == bot.id }
        if (index < 0) return null
        val normalizedName = bot.name.trim()
        require(normalizedName.isNotEmpty()) { "Bot 名称不能为空" }
        require(normalizedName.length <= MAX_NAME_CHARS) { "Bot 名称不能超过 $MAX_NAME_CHARS 个字符" }
        val normalizedDirectory = bot.workingDirectory.trim()
        require(normalizedDirectory.isNotEmpty()) { "Bot 工作目录不能为空" }
        val existing = storedBots[index]
        val normalized =
            bot.copy(
                name = normalizedName,
                role = bot.role.trim().take(MAX_ROLE_CHARS),
                tagline = bot.tagline?.trim()?.takeIf { it.isNotEmpty() }?.take(MAX_TAGLINE_CHARS),
                systemPrompt = bot.systemPrompt.trim().take(MAX_SYSTEM_PROMPT_CHARS),
                workingDirectory = normalizedDirectory,
                createdAtMillis = existing.createdAtMillis,
                updatedAtMillis = clock(),
            )
        storedBots = storedBots.toMutableList().also { it[index] = normalized.toStored() }
        persistLocked()
        publishLocked()
        return normalized
    }

    @Synchronized
    fun delete(id: String): Boolean {
        if (storedBots.none { it.id == id }) return false
        storedBots = storedBots.filterNot { it.id == id }
        storedMemories = storedMemories.filterNot { it.botId == id }
        storedConversations = storedConversations.filterNot { it.botId == id }
        persistLocked()
        publishLocked()
        return true
    }

    @Synchronized
    fun blob(id: String): Bot? = storedBots.firstOrNull { it.id == id }?.toModel()

    @Synchronized
    fun setPinned(id: String, pinned: Boolean): Boolean = mutateBot(id) { it.copy(pinned = pinned) }

    @Synchronized
    fun setArchived(id: String, archived: Boolean): Boolean = mutateBot(id) { it.copy(archived = archived) }

    /** Persists explicit ordering for the provided ids; other Bots keep relative order after them. */
    @Synchronized
    fun reorder(orderedIds: List<String>): Boolean {
        val order = orderedIds.distinct()
        val present = order.filter { id -> storedBots.any { it.id == id } }
        if (present.isEmpty()) return false
        val rest = storedBots.map { it.id }.filterNot { it in present }
        val byId = storedBots.associateBy { it.id }
        storedBots =
            (present + rest).mapIndexed { index, id ->
                val bot = byId.getValue(id)
                if (bot.sortOrder == index) bot else bot.copy(sortOrder = index)
            }
        persistLocked()
        publishLocked()
        return true
    }

    @Synchronized
    fun saveMemory(
        botId: String,
        content: String,
        source: BotMemorySource = BotMemorySource.USER,
        parentRevisionId: String? = null,
    ): BotMemory? {
        if (storedBots.none { it.id == botId }) return null
        val now = clock()
        val normalized = content.trim().take(MAX_MEMORY_CHARS)
        val existing = storedMemories.firstOrNull { it.botId == botId }
        if (existing != null && existing.content == normalized && source == BotMemorySource.USER) {
            return existing.toModel()
        }
        val revision =
            StoredBotMemoryRevision(
                id = idGenerator(),
                content = normalized,
                source = source.name,
                createdAtMillis = now,
                parentId = parentRevisionId ?: existing?.revisions?.lastOrNull()?.id,
            )
        val updatedMemory =
            StoredBotMemory(
                botId = botId,
                content = normalized,
                updatedAtMillis = now,
                revisions = ((existing?.revisions.orEmpty() + revision).takeLast(MAX_MEMORY_REVISIONS)),
            )
        storedMemories =
            storedMemories.filterNot { it.botId == botId } + updatedMemory
        mutateBotLocked(botId) { it.copy(updatedAtMillis = now) }
        persistLocked()
        publishLocked()
        return updatedMemory.toModel()
    }

    @Synchronized
    fun restoreMemoryRevision(botId: String, revisionId: String): BotMemory? {
        val memory = storedMemories.firstOrNull { it.botId == botId } ?: return null
        val revision = memory.revisions.firstOrNull { it.id == revisionId } ?: return null
        return saveMemory(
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
    @Synchronized
    fun linkConversation(
        botId: String,
        conversationId: String,
        runtimeId: String,
        workspacePath: String,
        title: String? = null,
        lastMessagePreview: String? = null,
    ): BotConversationMeta? {
        val bot = storedBots.firstOrNull { it.id == botId } ?: return null
        val normalizedConversationId = conversationId.trim()
        if (normalizedConversationId.isEmpty()) return null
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
                        ?: existing?.lastMessagePreview,
                pinned = existing?.pinned ?: false,
                archived = existing?.archived ?: false,
                createdAtMillis = existing?.createdAtMillis ?: now,
                updatedAtMillis = now,
            )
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
        // Keep existing load-time invariants if a Bot was deleted concurrently.
        if (storedBots.none { it.id == bot.id }) return null
        persistLocked()
        publishLocked()
        return updated.toModel()
    }

    @Synchronized
    fun removeConversation(botId: String, conversationId: String): Boolean {
        val before = storedConversations.size
        storedConversations =
            storedConversations.filterNot { it.botId == botId && it.conversationId == conversationId }
        if (storedConversations.size == before) return false
        val remaining =
            storedConversations.filter { it.botId == botId }.maxByOrNull { it.updatedAtMillis }
        storedBots =
            storedBots.map { stored ->
                if (stored.id == botId && stored.lastConversationId == conversationId) {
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
        persistLocked()
        publishLocked()
        return true
    }

    fun memory(botId: String): BotMemory? = mutableMemories.value[botId]

    fun conversationsFor(botId: String): List<BotConversationMeta> =
        mutableConversations.value.filter { it.botId == botId }.sortedByDescending { it.updatedAtMillis }

    @Synchronized
    fun reloadFromDisk() {
        val store = readStore()
        storedBots = store.bots
        storedMemories = store.memories
        storedConversations = store.conversations
        corruptBackupPending = store.corrupt
        mutableLoadError.value = store.error
        publishLocked()
    }

    private fun mutateBot(id: String, transform: (StoredBot) -> StoredBot): Boolean {
        val index = storedBots.indexOfFirst { it.id == id }
        if (index < 0) return false
        val updated = transform(storedBots[index]).copy(updatedAtMillis = clock())
        storedBots = storedBots.toMutableList().also { it[index] = updated }
        persistLocked()
        publishLocked()
        return true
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
    }

    private fun persistLocked() {
        if (corruptBackupPending) {
            runCatching {
                if (storeFile.isFile) {
                    val backup = File(storeDirectory, "bots.json.corrupt-${clock()}")
                    Files.copy(storeFile.toPath(), backup.toPath(), StandardCopyOption.REPLACE_EXISTING)
                }
            }
            corruptBackupPending = false
        }
        val store =
            StoredBotFile(
                schemaVersion = SCHEMA_VERSION,
                bots = storedBots,
                memories = storedMemories,
                conversations = storedConversations,
            )
        val encoded = json.encodeToString(store)
        storeDirectory.mkdirs()
        val staging = File.createTempFile("bots.", ".staged", storeDirectory)
        try {
            staging.writeText(encoded, Charsets.UTF_8)
            try {
                Files.move(
                    staging.toPath(),
                    storeFile.toPath(),
                    StandardCopyOption.ATOMIC_MOVE,
                    StandardCopyOption.REPLACE_EXISTING,
                )
            } catch (_: Exception) {
                Files.move(
                    staging.toPath(),
                    storeFile.toPath(),
                    StandardCopyOption.REPLACE_EXISTING,
                )
            }
            runCatching {
                if (backupFile.exists()) backupFile.delete()
                Files.copy(storeFile.toPath(), backupFile.toPath(), StandardCopyOption.REPLACE_EXISTING)
            }
        } finally {
            if (staging.exists()) staging.delete()
        }
        mutableLoadError.value = null
    }

    private fun loadInitialStore(): StoredLoad =
        if (!storeFile.isFile) {
            StoredLoad(emptyList(), emptyList(), emptyList(), corrupt = false, error = null)
        } else {
            readStore()
        }

    private fun readStore(): StoredLoad {
        return try {
            val decoded = json.decodeFromString<StoredBotFile>(storeFile.readText(Charsets.UTF_8))
            val bots = decoded.bots.filter { bot -> bot.id.isNotBlank() && bot.name.isNotBlank() }
            val botIds = bots.mapTo(mutableSetOf()) { it.id }
            val memories = decoded.memories.filter { it.botId in botIds }
            val conversations = decoded.conversations.filter { it.botId in botIds }
            StoredLoad(bots, memories, conversations, corrupt = false, error = null)
        } catch (error: Exception) {
            StoredLoad(
                bots = emptyList(),
                memories = emptyList(),
                conversations = emptyList(),
                corrupt = true,
                error = "Bot 数据文件损坏，已保留原文件备份并加载为空列表：${error.javaClass.simpleName}",
            )
        }
    }

    private fun StoredBot.toModel(): Bot =
        Bot(
            id = id,
            name = name,
            role = role,
            avatar = BotAvatar(iconId = avatarIconId, colorId = avatarColorId, customImageRelativePath = avatarImagePath),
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
            avatarIconId = avatar.iconId,
            avatarColorId = avatar.colorId,
            avatarImagePath = avatar.customImageRelativePath,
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

    private data class StoredLoad(
        val bots: List<StoredBot>,
        val memories: List<StoredBotMemory>,
        val conversations: List<StoredBotConversation>,
        val corrupt: Boolean,
        val error: String?,
    )

    @Serializable
    private data class StoredBotFile(
        val schemaVersion: Int = SCHEMA_VERSION,
        val bots: List<StoredBot> = emptyList(),
        val memories: List<StoredBotMemory> = emptyList(),
        val conversations: List<StoredBotConversation> = emptyList(),
    )

    @Serializable
    private data class StoredBot(
        val id: String,
        val name: String,
        val role: String = "",
        val tagline: String? = null,
        val avatarIconId: String = "code",
        val avatarColorId: String = "blue",
        val avatarImagePath: String? = null,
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
    }
}
