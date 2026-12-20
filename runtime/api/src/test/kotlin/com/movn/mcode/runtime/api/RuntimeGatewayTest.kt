package com.movn.mcode.runtime.api

import com.movn.mcode.core.model.AgentKind
import com.movn.mcode.core.model.ConversationRef
import com.movn.mcode.core.model.RuntimeBackendKind
import com.movn.mcode.core.model.RuntimeBackendRef
import com.movn.mcode.core.model.RuntimeEngineMode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Test

class RuntimeGatewayTest {
    private val orcaRef =
        RuntimeBackendRef("orca-local", RuntimeBackendKind.ORCA_LOCAL, "orca-install-1", "Orca")
    private val codexRef =
        RuntimeBackendRef("codex-local", RuntimeBackendKind.CODEX_LOCAL, "installed", "Codex")
    private val openCodeRef =
        RuntimeBackendRef("local-android", RuntimeBackendKind.OPENCODE_LOCAL, "installed", "OpenCode")
    private val antigravityRef =
        RuntimeBackendRef("antigravity-local", RuntimeBackendKind.ANTIGRAVITY_LOCAL, "installed", "Antigravity")

    private fun gateway(initial: RuntimeEngineMode): RuntimeGateway =
        RuntimeGateway(initial).apply {
            registerBackend(RegisteredBackend(codexRef, setOf(AgentKind.CODEX)))
            registerBackend(RegisteredBackend(openCodeRef, setOf(AgentKind.OPENCODE)))
            registerBackend(RegisteredBackend(antigravityRef, setOf(AgentKind.ANTIGRAVITY)))
        }

    @Test
    fun `orca primary selects orca for new conversations when registered`() {
        val gateway = gateway(RuntimeEngineMode.ORCA_PRIMARY)
        gateway.registerBackend(
            RegisteredBackend(orcaRef, setOf(AgentKind.CODEX, AgentKind.OPENCODE, AgentKind.ANTIGRAVITY)),
        )
        assertEquals(orcaRef, gateway.backendForNewConversation(AgentKind.CODEX))
        assertEquals(orcaRef, gateway.backendForNewConversation(AgentKind.ANTIGRAVITY))
    }

    @Test
    fun `orca primary falls back to native for a new conversation when orca is not registered`() {
        val gateway = gateway(RuntimeEngineMode.ORCA_PRIMARY)
        assertEquals(codexRef, gateway.backendForNewConversation(AgentKind.CODEX))
        assertEquals(openCodeRef, gateway.backendForNewConversation(AgentKind.OPENCODE))
        assertEquals(antigravityRef, gateway.backendForNewConversation(AgentKind.ANTIGRAVITY))
    }

    @Test
    fun `native mode never selects orca`() {
        val gateway = gateway(RuntimeEngineMode.NATIVE)
        gateway.registerBackend(RegisteredBackend(orcaRef, AgentKind.entries.toSet()))
        assertEquals(codexRef, gateway.backendForNewConversation(AgentKind.CODEX))
    }

    @Test
    fun `existing conversation binding is stable across engine mode changes`() {
        val gateway = gateway(RuntimeEngineMode.NATIVE)
        gateway.registerBackend(RegisteredBackend(orcaRef, AgentKind.entries.toSet()))
        val bound = ConversationRef(codexRef.id, codexRef.instanceId, "native-thread-7")
        gateway.setEngineMode(RuntimeEngineMode.ORCA_PRIMARY)
        val resolved = gateway.resolve(bound)
        assertEquals(codexRef, resolved?.ref)
        assertEquals("native-thread-7", bound.nativeSessionId)
    }

    @Test
    fun `instance mismatch never resolves to a different backend install`() {
        val gateway = gateway(RuntimeEngineMode.ORCA_PRIMARY)
        gateway.registerBackend(RegisteredBackend(orcaRef, AgentKind.entries.toSet()))
        val stale = ConversationRef(orcaRef.id, "old-install", "session-1")
        assertNull(gateway.resolve(stale))
        assertNull(gateway.resolve(stale.copy(backendId = "missing")))
    }

    @Test
    fun `adapter lookup returns the registered adapter for the selected backend`() {
        val orcaAdapter = FakeAdapter(orcaRef)
        val gateway = gateway(RuntimeEngineMode.ORCA_PRIMARY)
        gateway.registerBackend(RegisteredBackend(orcaRef, setOf(AgentKind.CODEX), orcaAdapter))
        assertSame(orcaAdapter, gateway.adapterForNewConversation(AgentKind.CODEX))
    }

    private class FakeAdapter(override val backend: RuntimeBackendRef) : AgentRuntimePort {
        override fun supportsAgent(agent: AgentKind): Boolean = true

        override fun capabilitiesFor(agent: AgentKind) =
            com.movn.mcode.core.model.AgentRuntimeCapabilities(agent)

        override fun observeHealth() = kotlinx.coroutines.flow.emptyFlow<com.movn.mcode.core.model.RuntimeHealth>()

        override fun observeAgents() = kotlinx.coroutines.flow.emptyFlow<List<AgentDescriptor>>()

        override suspend fun listConversations() = RuntimeResult.Success(emptyList<com.movn.mcode.core.model.ConversationSummary>())

        override fun observeConversation(conversationId: com.movn.mcode.core.model.ConversationId) =
            kotlinx.coroutines.flow.emptyFlow<com.movn.mcode.core.model.ConversationEvent>()

        override suspend fun createConversation(request: CreateConversationRequest) =
            RuntimeResult.Failure(RuntimeCallError.BackendUnavailable("not implemented in fake"))

        override suspend fun sendTurn(conversationId: com.movn.mcode.core.model.ConversationId, turn: com.movn.mcode.core.model.UserTurn) =
            RuntimeResult.Failure(RuntimeCallError.BackendUnavailable("not implemented in fake"))

        override suspend fun respondToApproval(
            conversationId: com.movn.mcode.core.model.ConversationId,
            requestId: String,
            decision: ApprovalDecision,
        ) = RuntimeResult.Success(Unit)

        override suspend fun respondToQuestion(
            conversationId: com.movn.mcode.core.model.ConversationId,
            requestId: String,
            answer: QuestionAnswer,
        ) = RuntimeResult.Success(Unit)

        override suspend fun cancelTurn(conversationId: com.movn.mcode.core.model.ConversationId, turnId: String?) =
            RuntimeResult.Success(Unit)

        override suspend fun updateSessionOptions(
            conversationId: com.movn.mcode.core.model.ConversationId,
            patch: com.movn.mcode.core.model.SessionOptionsPatch,
        ) = RuntimeResult.Success(Unit)

        override suspend fun closeConversation(conversationId: com.movn.mcode.core.model.ConversationId) =
            RuntimeResult.Success(Unit)
    }
}
