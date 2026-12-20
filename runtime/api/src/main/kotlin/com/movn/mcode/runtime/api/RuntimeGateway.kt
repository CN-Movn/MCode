package com.movn.mcode.runtime.api

import com.movn.mcode.core.model.AgentKind
import com.movn.mcode.core.model.ConversationRef
import com.movn.mcode.core.model.RuntimeBackendKind
import com.movn.mcode.core.model.RuntimeBackendRef
import com.movn.mcode.core.model.RuntimeEngineMode

data class RegisteredBackend(
    val ref: RuntimeBackendRef,
    val supportedAgents: Set<AgentKind>,
    val adapter: AgentRuntimePort? = null,
)

/**
 * Chooses backends for *new* conversations and resolves existing conversation bindings.
 *
 * Invariants:
 * - a conversation binding is immutable; changing [setEngineMode] never reroutes an existing
 *   conversation, and an instance-id mismatch resolves to null instead of a different install;
 * - ORCA_PRIMARY prefers the registered Orca backend for supported agents and only uses a native
 *   backend when no Orca adapter is registered/eligible for that agent;
 * - NATIVE mode never routes to Orca.
 */
class RuntimeGateway(initialMode: RuntimeEngineMode = RuntimeEngineMode.NATIVE) {
    private val registered = linkedMapOf<String, RegisteredBackend>()
    private var mode: RuntimeEngineMode = initialMode

    @Synchronized
    fun registerBackend(backend: RegisteredBackend) {
        registered[backend.ref.id] = backend
    }

    @Synchronized
    fun unregisterBackend(backendId: String) {
        registered.remove(backendId)
    }

    @Synchronized
    fun setEngineMode(next: RuntimeEngineMode) {
        mode = next
    }

    @Synchronized
    fun engineMode(): RuntimeEngineMode = mode

    @Synchronized
    fun backend(backendId: String): RuntimeBackendRef? = registered[backendId]?.ref

    @Synchronized
    fun registeredBackends(): List<RegisteredBackend> = registered.values.toList()

    /** Backend for a brand-new conversation; null means no installed adapter can serve [agent]. */
    @Synchronized
    fun backendForNewConversation(
        agent: AgentKind,
        requestedMode: RuntimeEngineMode = mode,
    ): RuntimeBackendRef? {
        if (requestedMode == RuntimeEngineMode.ORCA_PRIMARY) {
            registered.values
                .firstOrNull {
                    it.ref.kind == RuntimeBackendKind.ORCA_LOCAL && agent in it.supportedAgents
                }?.let { return it.ref }
        }
        return nativeBackendFor(agent)?.ref
    }

    /** Resolves the adapter for an existing binding. Never substitutes another backend or install. */
    @Synchronized
    fun resolve(ref: ConversationRef): RegisteredBackend? {
        val backend = registered[ref.backendId] ?: return null
        if (backend.ref.instanceId != ref.backendInstanceId) return null
        return backend
    }

    @Synchronized
    fun adapterForNewConversation(
        agent: AgentKind,
        requestedMode: RuntimeEngineMode = mode,
    ): AgentRuntimePort? {
        val ref = backendForNewConversation(agent, requestedMode) ?: return null
        return registered[ref.id]?.adapter
    }

    private fun nativeBackendFor(agent: AgentKind): RegisteredBackend? {
        val preferredKind =
            when (agent) {
                AgentKind.CODEX -> RuntimeBackendKind.CODEX_LOCAL
                AgentKind.ANTIGRAVITY -> RuntimeBackendKind.ANTIGRAVITY_LOCAL
                AgentKind.OPENCODE -> RuntimeBackendKind.OPENCODE_LOCAL
            }
        return registered.values.firstOrNull {
            it.ref.kind == preferredKind && agent in it.supportedAgents
        } ?: registered.values.firstOrNull {
            it.ref.kind in NATIVE_KINDS && agent in it.supportedAgents
        }
    }

    private companion object {
        val NATIVE_KINDS =
            setOf(
                RuntimeBackendKind.OPENCODE_LOCAL,
                RuntimeBackendKind.CODEX_LOCAL,
                RuntimeBackendKind.ANTIGRAVITY_LOCAL,
                RuntimeBackendKind.OPENCODE_REMOTE,
            )
    }
}
