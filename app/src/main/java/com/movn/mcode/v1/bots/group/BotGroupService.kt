package com.movn.mcode.v1.bots.group

import com.movn.mcode.core.model.BotGroup
import com.movn.mcode.core.model.BotGroupMemberSession
import com.movn.mcode.core.model.BotGroupMessage
import com.movn.mcode.core.model.BotGroupOrchestration
import com.movn.mcode.v1.bots.BotRepository
import com.yugahashimoto.andcode.AndCodeApplication
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

/**
 * Root-facing facade for multi-Bot group chats.
 *
 * Owns the [BotGroupRepository], [BotGroupOrchestrator] and optional Bot-membership observer.
 * When constructed with `observeBotDeletions = true` (default), deleting a Bot from [BotRepository]
 * automatically removes it from every group (dropping groups left with fewer than two members).
 *
 * UI entry points are
 * [com.movn.mcode.v1.bots.group.ui.V1BotGroupEditorRoute],
 * [com.movn.mcode.v1.bots.group.ui.V1BotGroupChatRoute] and
 * [com.movn.mcode.v1.bots.group.ui.rememberBotGroupService].
 */
class BotGroupService(
    val repository: BotGroupRepository,
    val orchestrator: BotGroupOrchestrator,
    private val bots: BotRepository,
    private val scope: CoroutineScope,
    observeBotDeletions: Boolean = true,
) {
    val groups: StateFlow<List<BotGroup>> = repository.groups
    val messages: StateFlow<Map<String, List<BotGroupMessage>>> = repository.messages
    val memberSessions: StateFlow<List<BotGroupMemberSession>> = repository.memberSessions
    val ownedSessionIds: StateFlow<Set<String>> = repository.ownedSessionIds
    val loadError: StateFlow<String?> = repository.loadError
    val runStates: StateFlow<Map<String, BotGroupRunState>> = orchestrator.runStates

    private val membershipJob: Job? =
        if (observeBotDeletions) {
            scope.launch {
                bots.bots
                    .map { list -> list.mapTo(mutableSetOf()) { it.id } }
                    .distinctUntilChanged()
                    .collect { ids ->
                        runCatching { repository.syncWithBots(ids) }
                    }
            }
        } else {
            null
        }

    fun group(groupId: String): BotGroup? = repository.group(groupId)

    fun messagesFor(groupId: String): List<BotGroupMessage> = repository.messagesFor(groupId)

    fun runState(groupId: String): BotGroupRunState? = runStates.value[groupId]

    fun memberSession(groupId: String, botId: String): BotGroupMemberSession? =
        repository.memberSession(groupId, botId)

    fun createGroup(
        name: String,
        memberBotIds: List<String>,
        orchestration: BotGroupOrchestration = BotGroupOrchestration(),
    ): BotGroup = repository.createGroup(name, memberBotIds, orchestration)

    fun updateGroup(
        groupId: String,
        name: String,
        memberBotIds: List<String>,
        orchestration: BotGroupOrchestration,
    ): BotGroup? = repository.updateGroup(groupId, name, memberBotIds, orchestration)

    fun renameGroup(groupId: String, name: String): BotGroup? = repository.renameGroup(groupId, name)

    fun setPinned(groupId: String, pinned: Boolean): Boolean = repository.setPinned(groupId, pinned)

    fun setArchived(groupId: String, archived: Boolean): Boolean = repository.setArchived(groupId, archived)

    fun updateMembers(groupId: String, memberBotIds: List<String>): BotGroup? =
        repository.updateMembers(groupId, memberBotIds)

    fun updateOrchestration(groupId: String, orchestration: BotGroupOrchestration): BotGroup? =
        repository.updateOrchestration(groupId, orchestration)

    fun deleteGroup(groupId: String): Boolean = repository.deleteGroup(groupId)

    fun sendUserMessage(
        groupId: String,
        text: String,
        broadcast: Boolean = false,
        targetBotIds: List<String>? = null,
    ): BotGroupSendResult = orchestrator.sendUserMessage(groupId, text, broadcast, targetBotIds)

    suspend fun awaitGroupIdle(
        groupId: String,
        taskId: String? = null,
        timeoutMillis: Long = BotGroupOrchestrator.DEFAULT_AWAIT_TIMEOUT_MS,
    ): BotGroupRunState? = orchestrator.awaitGroupIdle(groupId, taskId, timeoutMillis)

    fun cancelGroupRun(groupId: String): Boolean = orchestrator.cancelGroupRun(groupId)

    fun retryMessage(groupId: String, messageId: String): Boolean =
        orchestrator.retryMessage(groupId, messageId)

    /** Reloads groups/messages from disk (for recovery after an external/corrupt store event). */
    fun reloadFromDisk() {
        repository.reloadFromDisk()
    }

    /** Removes memberships for Bots that no longer exist and drops groups below two members. */
    fun syncMembershipWithBots() {
        runCatching {
            val ids = bots.bots.value.mapTo(mutableSetOf()) { it.id }
            repository.syncWithBots(ids)
        }
    }

    /** Stops this service's Bot-membership observer; the caller owns [scope] cancellation. */
    fun close() {
        membershipJob?.cancel()
    }

    companion object {
        /**
         * Builds a production service wired to the app's real runtime registry, activity event
         * stream, auto-accept preference and Bot repository.
         *
         * The caller (root) owns [scope]; use a long-lived app scope (`SupervisorJob() +
         * Dispatchers.Default`) so runs survive screen navigation.
         */
        fun createProduction(
            app: AndCodeApplication,
            scope: CoroutineScope,
            repository: BotGroupRepository = BotGroupRepository(app, app.bots),
            executor: BotGroupTurnExecutor =
                RuntimeBotGroupTurnExecutor(
                    runtimeRegistry = app.runtimeRegistry,
                    // Group turns must not depend on which runtime is globally selected: subscribing
                    // directly keeps replies, idle and permission requests flowing for this Bot's
                    // runtime even when the Bots tab is looking at another agent.
                    eventsForRuntime = { runtimeId ->
                        app.runtimeRegistry.target(runtimeId)?.events() ?: emptyFlow()
                    },
                    unavailableMessage = { name ->
                        app.getString(com.yugahashimoto.andcode.R.string.v1_group_missing_runtime, name)
                    },
                    // Bots run with full access by default: group turns are background work and must
                    // not stall waiting for a manual tool-permission tap.
                    shouldAutoAccept = { true },
                    preferredModel = {
                        val preferences = app.preferences.state.value
                        BotGroupDefaultModelSelection(
                            providerId = preferences.providerId,
                            modelId = preferences.modelId,
                            agentId = preferences.agentId,
                        )
                    },
                    fallbackProviders = { runtimeId ->
                        app.catalogRepository.cachedProviders(runtimeId)?.takeIf { it.all.isNotEmpty() }
                            ?: app.catalogRepository.state.value.let { state ->
                                state.providers.takeIf {
                                    state.runtime?.id == runtimeId && it.all.isNotEmpty()
                                }
                            }
                    },
                ),
        ): BotGroupService {
            val orchestrator =
                BotGroupOrchestrator(
                    repository = repository,
                    bots = app.bots,
                    executor = executor,
                    scope = scope,
                )
            return BotGroupService(
                repository = repository,
                orchestrator = orchestrator,
                bots = app.bots,
                scope = scope,
            )
        }
    }
}
