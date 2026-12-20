package com.movn.mcode.core.model

/** Top-level provider categories shown in the unified subscription center. */
enum class AccountProvider(
    val id: String,
    val displayName: String,
) {
    CODEX("codex", "Codex"),
    ANTIGRAVITY("antigravity", "Antigravity"),
    OPENCODE("opencode", "OpenCode"),
    ;

    companion object {
        fun fromId(id: String?): AccountProvider? = entries.firstOrNull { it.id == id }
    }
}

enum class AuthState {
    CONNECTED,
    SIGNED_OUT,
    NEEDS_REAUTH,
    ERROR,
    UNKNOWN,
}

/**
 * How switching this account affects sessions. The account UI must explain the real behavior
 * instead of promising isolated parallel use where the provider does not support it.
 */
enum class AccountSwitchMode {
    /** Separate homes/credentials; new sessions can use the selected account independently. */
    ISOLATED_PARALLEL,

    /** One shared CLI login; new sessions use the selected account, running sessions may keep the old one. */
    SHARED_LOGIN_NEW_SESSIONS,

    /** Switching requires restarting the agent/runtime process. */
    RESTART_REQUIRED,

    /** The backend does not let this client switch accounts. */
    UNAVAILABLE,
}

data class AccountIssue(
    val code: String,
    val message: String,
    val recoverable: Boolean = true,
)

/**
 * A provider account as reported by a real backend. Fields that the provider/backend does not
 * return stay null; callers must never synthesize a plan name, email or usage value.
 */
data class ProviderAccount(
    val id: String,
    val provider: AccountProvider,
    val providerId: String,
    val backendId: String,
    val displayName: String,
    val accountLabel: String? = null,
    val planLabel: String? = null,
    val authState: AuthState = AuthState.UNKNOWN,
    val authMethod: String? = null,
    val switchMode: AccountSwitchMode = AccountSwitchMode.UNAVAILABLE,
    val isActive: Boolean = false,
    val canAdd: Boolean = false,
    val canRemove: Boolean = false,
    val lastVerifiedAtMillis: Long? = null,
    val issue: AccountIssue? = null,
)

enum class UsageWindowKind {
    FIVE_HOUR,
    WEEKLY,
    MONTHLY,
    ROLLING,
    CUSTOM,
    UNKNOWN,
}

data class UsageWindow(
    val id: String,
    val label: String,
    val kind: UsageWindowKind,
    val usedPercent: Float? = null,
    val remainingPercent: Float? = null,
    val resetsAtEpochSeconds: Long? = null,
    val limitReached: Boolean? = null,
    val scopeLabel: String? = null,
) {
    init {
        usedPercent?.let { require(it in 0f..100f) { "usedPercent must be in 0..100" } }
        remainingPercent?.let { require(it in 0f..100f) { "remainingPercent must be in 0..100" } }
        require(usedPercent != null || remainingPercent != null) {
            "A usage window needs a real usedPercent or remainingPercent from its source"
        }
    }

    val hasResetTime: Boolean get() = resetsAtEpochSeconds != null
}

data class UsageGroup(
    val id: String,
    val label: String? = null,
    val windows: List<UsageWindow> = emptyList(),
)

data class MoneyBalance(
    val amount: String,
    val currency: String,
)

enum class UsageStatus {
    OK,
    NOT_SUPPORTED,
    NOT_SIGNED_IN,
    STALE,
    ERROR,
}

enum class UsageSource(val label: String) {
    ORCA_ACCOUNTS_RPC("Orca accounts"),
    CODEX_APP_SERVER("Codex app-server"),
    AGY_USAGE_COMMAND("agy /usage"),
    OPENCODE_GO_API("OpenCode Go API"),
    NONE("未提供"),
}

sealed interface UsageSnapshot {
    val providerId: String
    val accountId: String?
    val source: UsageSource
    val fetchedAtMillis: Long

    data class Available(
        override val providerId: String,
        override val accountId: String?,
        override val source: UsageSource,
        override val fetchedAtMillis: Long,
        val groups: List<UsageGroup>,
        val balance: MoneyBalance? = null,
        val stale: Boolean = false,
    ) : UsageSnapshot

    data class Unavailable(
        override val providerId: String,
        override val accountId: String?,
        override val source: UsageSource,
        override val fetchedAtMillis: Long,
        val status: UsageStatus,
        val reason: String,
    ) : UsageSnapshot {
        init {
            require(status != UsageStatus.OK) { "Unavailable snapshots cannot have status OK" }
        }
    }
}
