package com.movn.mcode.v1.more.projects

import com.movn.mcode.core.model.Bot
import com.movn.mcode.v1.bots.group.BotGroupService
import com.yugahashimoto.andcode.AndCodeApplication
import com.yugahashimoto.andcode.data.repository.RuntimeSessionRef
import com.yugahashimoto.andcode.feature.archive.listArchivedChats
import com.yugahashimoto.andcode.feature.workspace.WorkspaceFolders
import com.yugahashimoto.andcode.runtime.WorkspaceRef
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withTimeoutOrNull

internal data class ProjectSessionTarget(
    val runtimeId: String?,
    val sessionId: String,
)

internal data class ProjectDeletionPlan(
    val sessions: List<ProjectSessionTarget> = emptyList(),
    val botIds: List<String> = emptyList(),
)

internal data class ProjectDeletionSummary(
    val botsDeleted: Int = 0,
    val sessionsDeleted: Int = 0,
    val sessionsFailed: Int = 0,
    val groupsAffected: Int = 0,
)

/**
 * Pure path/ownership rules for project deletion.
 *
 * A project owns its own folder and nested folders that are not themselves registered projects. That
 * matters for the common `/sdcard/Download` + `/sdcard/Download/MCode` layout: removing the parent
 * project must not take the nested project's chats or Bots with it.
 */
internal object ProjectDeletionRules {
    private const val GLOBAL_PROJECT_ID = "global"
    private const val WORKTREE_MARKER = "/.worktree/"

    fun canonicalProjectPath(path: String?): String? {
        val raw = path?.trim()?.replace('\\', '/')?.takeIf { it.isNotEmpty() } ?: return null
        val canonical = WorkspaceFolders.canonicalGuestPath(raw)
        val markerIndex = canonical.indexOf(WORKTREE_MARKER)
        val folded = if (markerIndex > 0) canonical.substring(0, markerIndex) else canonical
        return folded.takeIf { it != WorkspaceFolders.GUEST_ROOT }
    }

    fun isSameOrDescendant(
        path: String?,
        ancestor: String?,
    ): Boolean {
        val normalizedPath = canonicalProjectPath(path) ?: return false
        val normalizedAncestor = canonicalProjectPath(ancestor) ?: return false
        return normalizedPath == normalizedAncestor || normalizedPath.startsWith("$normalizedAncestor/")
    }

    /**
     * Longest registered project path that contains [path]. Nested registered projects therefore win
     * over their parent folder.
     */
    fun ownerProjectPath(
        path: String?,
        projects: Collection<WorkspaceRef>,
    ): String? {
        val normalized = canonicalProjectPath(path) ?: return null
        return projects
            .mapNotNull { canonicalProjectPath(it.path) }
            .filter { project -> normalized == project || normalized.startsWith("$project/") }
            .maxByOrNull { it.length }
    }

    private fun projectsIncludingTarget(
        target: WorkspaceRef,
        knownProjects: Collection<WorkspaceRef>,
    ): List<WorkspaceRef> {
        val targetPath = canonicalProjectPath(target.path) ?: return knownProjects.toList()
        return if (knownProjects.any { canonicalProjectPath(it.path) == targetPath }) {
            knownProjects.toList()
        } else {
            knownProjects + target
        }
    }

    fun sessionBelongsToProject(
        session: RuntimeSessionRef,
        target: WorkspaceRef,
        knownProjects: Collection<WorkspaceRef>,
    ): Boolean {
        val targetPath = canonicalProjectPath(target.path) ?: return false
        val owner = ownerProjectPath(session.session.directory, projectsIncludingTarget(target, knownProjects))
        if (owner != null) return owner == targetPath
        val targetProjectId = target.projectId?.takeIf { it.isNotBlank() && it != GLOBAL_PROJECT_ID }
        val sessionProjectId = session.session.projectId?.takeIf { it.isNotBlank() && it != GLOBAL_PROJECT_ID }
        return targetProjectId != null && sessionProjectId == targetProjectId
    }

    fun botBelongsToProject(
        bot: Bot,
        target: WorkspaceRef,
        knownProjects: Collection<WorkspaceRef>,
    ): Boolean {
        val targetPath = canonicalProjectPath(target.path) ?: return false
        val owner = ownerProjectPath(bot.workingDirectory, projectsIncludingTarget(target, knownProjects))
        return owner == targetPath
    }

    fun plan(
        target: WorkspaceRef,
        knownProjects: List<WorkspaceRef>,
        sessions: List<RuntimeSessionRef>,
        bots: List<Bot>,
    ): ProjectDeletionPlan {
        val sessionTargets = LinkedHashMap<Pair<String?, String>, ProjectSessionTarget>()
        sessions.forEach { session ->
            if (sessionBelongsToProject(session, target, knownProjects)) {
                val key = session.runtimeId to session.session.id
                sessionTargets.putIfAbsent(key, ProjectSessionTarget(session.runtimeId, session.session.id))
            }
        }
        val botIds =
            bots
                .filter { botBelongsToProject(it, target, knownProjects) }
                .map { it.id }
                .distinct()
        return ProjectDeletionPlan(sessions = sessionTargets.values.toList(), botIds = botIds)
    }
}

/**
 * Deletes everything a project owns: its chats (including archived and Bot/group member sessions),
 * the Bots whose working directory belongs to it, their schedules, and their group memberships.
 *
 * The folder itself is erased separately by [com.yugahashimoto.andcode.feature.workspace.WorkspaceViewModel]
 * so a failed folder delete can leave the metadata untouched.
 */
@Suppress("LongParameterList", "LongMethod")
internal suspend fun deleteProjectContent(
    app: AndCodeApplication,
    botGroupService: BotGroupService?,
    target: WorkspaceRef,
    knownProjects: List<WorkspaceRef>,
    includeNestedProjects: Boolean = false,
    onSessionsDeleted: (Set<String>) -> Unit = {},
    onBotsDeleted: (Set<String>) -> Unit = {},
): ProjectDeletionSummary {
    val targetPath = ProjectDeletionRules.canonicalProjectPath(target.path)
    val effectiveProjects =
        if (includeNestedProjects && targetPath != null) {
            knownProjects.filterNot { project ->
                val path = ProjectDeletionRules.canonicalProjectPath(project.path) ?: return@filterNot false
                path != targetPath && path.startsWith("$targetPath/")
            }
        } else {
            knownProjects
        }
    val runtimeTargets = app.runtimeRegistry.targets.value
    // Archived lists can start a slow runtime backend; never hold the whole deletion hostage to
    // one, but still include whatever answers promptly.
    val archivedSessions =
        (
            withTimeoutOrNull(2_500L) {
                try {
                    listArchivedChats(runtimeTargets)
                } catch (cancellation: CancellationException) {
                    throw cancellation
                } catch (_: Exception) {
                    emptyList()
                }
            } ?: emptyList()
            )
            .map { RuntimeSessionRef(it.runtimeId, it.agent, it.session) }
    val allSessions =
        (app.catalogRepository.allSessions.value + archivedSessions)
            .distinctBy { it.runtimeId to it.session.id }
    val plan =
        ProjectDeletionRules.plan(
            target = target,
            knownProjects = effectiveProjects,
            sessions = allSessions,
            bots = app.bots.bots.value,
        )

    // A deleted Bot's linked conversations and group-member turns belong to that Bot even when the
    // runtime did not list their directory through the normal catalog refresh. Sessions are keyed
    // by id so a link without a runtime id cannot make the same session fail on a second delete.
    val sessionTargets = LinkedHashMap<String, ProjectSessionTarget>()
    fun addSessionTarget(
        runtimeId: String?,
        rawSessionId: String?,
    ) {
        val sessionId = rawSessionId?.trim()?.takeIf { it.isNotEmpty() } ?: return
        val normalizedRuntimeId = runtimeId?.trim()?.takeIf { it.isNotEmpty() }
        val existing = sessionTargets[sessionId]
        if (existing == null || (existing.runtimeId == null && normalizedRuntimeId != null)) {
            sessionTargets[sessionId] = ProjectSessionTarget(normalizedRuntimeId, sessionId)
        }
    }
    plan.sessions.forEach { session -> addSessionTarget(session.runtimeId, session.sessionId) }
    val botIds = plan.botIds.toSet()
    if (botIds.isNotEmpty()) {
        botIds.forEach { botId ->
            app.bots.conversationsFor(botId).forEach { meta ->
                addSessionTarget(meta.runtimeId, meta.conversationId.value)
            }
        }
        botGroupService?.let { service ->
            service.memberSessions.value
                .filter { it.botId in botIds }
                .forEach { member -> addSessionTarget(member.runtimeId, member.sessionId) }
            service.messages.value.values
                .flatten()
                .filter { message -> message.senderBotId in botIds && !message.sessionId.isNullOrBlank() }
                .forEach { message -> addSessionTarget(message.runtimeId, message.sessionId) }
        }
    }

    val groupsAffected =
        botGroupService
            ?.groups
            ?.value
            ?.count { group -> group.memberBotIds.any { it in botIds } }
            ?: 0

    val deletedBotIds = LinkedHashSet<String>()
    plan.botIds.forEach { botId ->
        val removedSchedules = runCatching { app.scheduleRepository.deleteForBot(botId) }.getOrDefault(emptyList())
        if (removedSchedules.isNotEmpty()) {
            removedSchedules.forEach { schedule -> runCatching { app.scheduleManager.cancel(schedule.id) } }
            runCatching { app.scheduleManager.rescheduleAll() }
        }
        if (runCatching { app.bots.delete(botId) }.getOrDefault(false)) {
            deletedBotIds += botId
        }
    }
    if (deletedBotIds.isNotEmpty()) {
        // Synchronous in addition to the service's own observer, so the group store is already
        // consistent when the deletion confirmation reports success.
        runCatching { botGroupService?.syncMembershipWithBots() }
    }

    val targetsById = runtimeTargets.associateBy { it.id }
    val sessionsByRuntime = LinkedHashMap<String?, MutableList<ProjectSessionTarget>>()
    sessionTargets.values.forEach { session ->
        val runtimeId = session.runtimeId?.trim()?.takeIf { it.isNotEmpty() }
        sessionsByRuntime.getOrPut(runtimeId) { mutableListOf() } += session
    }
    val deletedSessionIds = LinkedHashSet<String>()
    val failedSessionIds = LinkedHashSet<String>()
    val sessionOutcomes =
        coroutineScope {
            sessionsByRuntime
                .map { (runtimeId, sessions) ->
                    async {
                        val ids = sessions.map { it.sessionId }
                        val deleted =
                            if (runtimeId != null) {
                                val target = targetsById[runtimeId]
                                if (target == null) {
                                    emptySet()
                                } else {
                                    try {
                                        target.deleteSessions(ids)
                                    } catch (cancellation: CancellationException) {
                                        throw cancellation
                                    } catch (_: Exception) {
                                        emptySet()
                                    }
                                }
                            } else {
                                val remaining = ids.toMutableList()
                                val found = LinkedHashSet<String>()
                                runtimeTargets.forEach { target ->
                                    if (remaining.isEmpty()) return@forEach
                                    val result =
                                        try {
                                            target.deleteSessions(remaining)
                                        } catch (cancellation: CancellationException) {
                                            throw cancellation
                                        } catch (_: Exception) {
                                            emptySet()
                                        }
                                    found += result
                                    remaining.removeAll(result)
                                }
                                found
                            }
                        deleted to ids
                    }
                }
                .awaitAll()
        }
    sessionOutcomes.forEach { (deleted, ids) ->
        val done = deleted.toSet()
        ids.forEach { id ->
            if (id in done) {
                deletedSessionIds += id
            } else {
                failedSessionIds += id
            }
        }
    }
    if (deletedSessionIds.isNotEmpty()) {
        val ids = deletedSessionIds.toSet()
        runCatching { onSessionsDeleted(ids) }
        runCatching { app.catalogRepository.forgetSessions(ids) }
        ids.forEach { id -> runCatching { app.messageSearch.forget(id) } }
    }
    if (deletedBotIds.isNotEmpty()) {
        runCatching { onBotsDeleted(deletedBotIds.toSet()) }
    }
    runCatching { app.catalogRepository.refreshSessionsOnly() }

    return ProjectDeletionSummary(
        botsDeleted = deletedBotIds.size,
        sessionsDeleted = deletedSessionIds.size,
        sessionsFailed = failedSessionIds.size,
        groupsAffected = groupsAffected,
    )
}
