package com.movn.mcode.runtime.orca

/**
 * Client-side RPC method allowlist.
 *
 * The desktop enforces `MOBILE_RPC_METHOD_ALLOWLIST` from
 * `src/main/runtime/rpc/server/runtime-rpc-mobile-method-routing.ts`, but a compromised or
 * misconfigured host must not be able to talk this client into calling mutating desktop methods
 * through the adapter. The default set is intentionally small and read/basic-only; callers that
 * need more methods (for example agent-session subscribe) must opt in explicitly with [allow] or
 * construct an allowlist with additional methods.
 */
class OrcaMethodAllowlist(
    initialMethods: Iterable<String> = DEFAULT_METHODS,
) {
    private val allowed = LinkedHashSet<String>()

    init {
        for (method in initialMethods) {
            if (isValidMethodName(method)) allowed.add(method)
        }
    }

    /** Adds [method] when it is a syntactically valid RPC method name; returns true if newly added. */
    @Synchronized
    fun allow(method: String): Boolean = isValidMethodName(method) && allowed.add(method)

    @Synchronized
    fun allowAll(methods: Iterable<String>) {
        for (method in methods) {
            if (isValidMethodName(method)) allowed.add(method)
        }
    }

    /** Removes [method]; returns true when it was present. */
    @Synchronized
    fun revoke(method: String): Boolean = allowed.remove(method)

    @Synchronized
    fun isAllowed(method: String): Boolean = method in allowed

    /** Snapshot of currently allowed methods. */
    @Synchronized
    fun methods(): Set<String> = LinkedHashSet(allowed)

    @Synchronized
    fun copy(): OrcaMethodAllowlist = OrcaMethodAllowlist(allowed)

    override fun toString(): String = "OrcaMethodAllowlist(size=${methods().size}, methods=${methods().sorted()})"

    companion object {
        /**
         * Default approved methods, all present in the upstream mobile allowlist and safe for the
         * R1 read/basic client path. Unsubscribe counterparts for allowed streaming methods are
         * included so subscription cleanup can always be sent.
         */
        val DEFAULT_METHODS: Set<String> =
            linkedSetOf(
                "status.get",
                "host.platform",
                "accounts.list",
                "accounts.subscribe",
                "accounts.unsubscribe",
                "worktree.list",
                "worktree.ps",
                "git.status",
                "agentSession.modelCatalog",
                "agentSession.options",
                "agentSession.commands",
                "agentSession.subscribeStatus",
                "agentSession.unsubscribe",
                "session.tabs.list",
                "session.tabs.subscribe",
                "session.tabs.unsubscribe",
            )

        /**
         * Product runtime methods used by `OrcaAgentRuntimeAdapter` and
         * `OrcaAccountCenterAdapter`. This is a deliberate opt-in superset of [DEFAULT_METHODS]:
         * it only adds the structured-session lifecycle and account read methods the adapters
         * actually call. Desktop-admin account/device/automation/files/terminal mutations stay
         * denied unless a later feature explicitly adds them.
         */
        val PRODUCT_METHODS: Set<String> =
            DEFAULT_METHODS +
                linkedSetOf(
                    "agentSession.agents",
                    "agentSession.create",
                    "agentSession.send",
                    "agentSession.cancel",
                    "agentSession.close",
                    "agentSession.history",
                    "agentSession.subscribe",
                    "agentSession.subscribeStatus",
                    "agentSession.unsubscribe",
                    "agentSession.respondToApproval",
                    "agentSession.respondToQuestion",
                    "agentSession.setOption",
                )

        /** Default policy for the product facing Orca runtime adapter. */
        fun product(): OrcaMethodAllowlist = OrcaMethodAllowlist(PRODUCT_METHODS)

        private val METHOD_NAME_PATTERN = Regex("^[A-Za-z][A-Za-z0-9_.-]{0,127}$")

        fun isValidMethodName(method: String): Boolean = METHOD_NAME_PATTERN.matches(method)

        fun default(): OrcaMethodAllowlist = OrcaMethodAllowlist(DEFAULT_METHODS)

        /** Default policy plus caller-approved additional methods (append policy). */
        fun withAdditional(additionalMethods: Iterable<String>): OrcaMethodAllowlist =
            OrcaMethodAllowlist(DEFAULT_METHODS).apply { allowAll(additionalMethods) }

        /** Replaces the default set entirely with the caller-provided methods. */
        fun restrictedTo(methods: Iterable<String>): OrcaMethodAllowlist = OrcaMethodAllowlist(methods)
    }
}
