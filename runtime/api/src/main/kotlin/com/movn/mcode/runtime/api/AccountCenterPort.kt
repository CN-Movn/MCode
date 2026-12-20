package com.movn.mcode.runtime.api

import com.movn.mcode.core.model.AccountProvider
import com.movn.mcode.core.model.ProviderAccount
import com.movn.mcode.core.model.UsageSnapshot
import kotlinx.coroutines.flow.Flow

/** A supported sign-in method reported by the backend/provider; never hard-coded in the UI. */
data class AccountAuthMethod(
    val id: String,
    val label: String,
    val kind: AuthMethodKind,
    val description: String? = null,
    val requiresBrowser: Boolean = false,
)

enum class AuthMethodKind {
    BROWSER_OAUTH,
    DEVICE_CODE,
    API_KEY,
    CLI_OAUTH,
    IMPORT_EXISTING,
}

sealed interface AccountAuthEvent {
    data class WaitingForUser(
        val authorizationUrl: String? = null,
        val userCode: String? = null,
        val instructions: String? = null,
    ) : AccountAuthEvent

    data class RequiresInput(
        val inputId: String,
        val label: String,
        val secret: Boolean = false,
    ) : AccountAuthEvent

    data class Completed(val accountId: String?) : AccountAuthEvent

    data class Failed(val message: String, val recoverable: Boolean = true) : AccountAuthEvent

    data object Cancelled : AccountAuthEvent
}

/**
 * Starts a real sign-in flow with the backend. Credentials are handled by the backend (agent home,
 * Orca credential store, OAuth store); MCode only observes status and never copies tokens.
 */
interface AccountAuthSession {
    val events: Flow<AccountAuthEvent>

    suspend fun submitInput(inputId: String, value: String): RuntimeResult<Unit>

    suspend fun cancel()
}

data class AccountSnapshot(
    val accounts: List<ProviderAccount>,
    val activeAccountId: String? = null,
    val refreshedAtMillis: Long,
    val backendId: String,
)

/**
 * Normalized account and usage access for the subscription center. Implementations may aggregate
 * several backends/providers; snapshots must preserve the real source, fetched time and nullability
 * rules described in ADR-0004.
 */
interface AccountCenterPort {
    fun observeAccounts(): Flow<AccountSnapshot>

    fun observeUsage(provider: AccountProvider, accountId: String? = null): Flow<UsageSnapshot>

    suspend fun refresh(provider: AccountProvider? = null): RuntimeResult<AccountSnapshot>

    suspend fun selectAccount(accountId: String): RuntimeResult<Unit>

    suspend fun removeAccount(accountId: String): RuntimeResult<Unit>

    fun authMethods(provider: AccountProvider): List<AccountAuthMethod>

    suspend fun beginSignIn(provider: AccountProvider, methodId: String): RuntimeResult<AccountAuthSession>
}
