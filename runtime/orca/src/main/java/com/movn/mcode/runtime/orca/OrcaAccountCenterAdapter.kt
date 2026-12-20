package com.movn.mcode.runtime.orca

import com.movn.mcode.core.model.AccountProvider
import com.movn.mcode.core.model.AccountSwitchMode
import com.movn.mcode.core.model.AuthState
import com.movn.mcode.core.model.MoneyBalance
import com.movn.mcode.core.model.ProviderAccount
import com.movn.mcode.core.model.UsageGroup
import com.movn.mcode.core.model.UsageSnapshot
import com.movn.mcode.core.model.UsageSource
import com.movn.mcode.core.model.UsageStatus
import com.movn.mcode.core.model.UsageWindow
import com.movn.mcode.core.model.UsageWindowKind
import com.movn.mcode.runtime.api.AccountAuthMethod
import com.movn.mcode.runtime.api.AccountAuthSession
import com.movn.mcode.runtime.api.AccountCenterPort
import com.movn.mcode.runtime.api.AccountSnapshot
import com.movn.mcode.runtime.api.RuntimeCallError
import com.movn.mcode.runtime.api.RuntimeResult
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

/**
 * Product `AccountCenterPort` backed by Orca's `accounts.list` / `accounts.subscribe` RPCs.
 *
 * Scope and truthfulness (ADR-0004):
 * - Maps only the three MCode agent providers from the real [AccountsSnapshot]: Codex,
 *   Antigravity and OpenCode/OpenCode Go. Orca-only providers (Claude, Devin, etc.) are ignored;
 * - Plan labels and emails appear only when the source payload carries them;
 * - Usage groups/windows are built from real `rateLimits.*.session/weekly/monthly/buckets`
 *   fields; missing/unavailable/error readings become [UsageSnapshot.Unavailable] with the
 *   source's status/failure reason, never a fabricated percentage;
 * - Account creation/removal/sign-in are not wired yet and report `NotSupported` instead of
 *   mutating Orca state or pretending success;
 * - Antigravity switching is shared-login semantics for new sessions, as documented by Orca.
 */
class OrcaAccountCenterAdapter(
    private val transport: OrcaRuntimeTransport,
    private val backendId: String,
    private val clock: () -> Long = { System.currentTimeMillis() },
) : AccountCenterPort {
    data class UsageKey(
        val provider: AccountProvider,
        val accountId: String?,
    )

    private val snapshotFlow =
        MutableStateFlow(
            AccountSnapshot(
                accounts = emptyList(),
                activeAccountId = null,
                refreshedAtMillis = 0L,
                backendId = backendId,
            ),
        )
    val snapshot: StateFlow<AccountSnapshot> = snapshotFlow.asStateFlow()

    private val usageFlow = MutableStateFlow<Map<UsageKey, UsageSnapshot>>(emptyMap())

    private val lock = Any()
    private var accountsSubscription: OrcaManagedSubscription? = null

    /**
     * Opens the persistent `accounts.subscribe` stream. Host `ready` and `snapshot` frames
     * replace the cached snapshot and usage; the [OrcaConnectionManager] replays the stream
     * after reconnect so the host's fresh snapshot converges.
     */
    fun start(): OrcaManagedSubscription {
        synchronized(lock) {
            accountsSubscription?.takeIf { !it.isClosed }?.let { return it }
            val handle =
                transport.subscribe("accounts.subscribe", JsonObject(emptyMap())) { frame ->
                    handleAccountsEvent(frame)
                }
            accountsSubscription = handle
            return handle
        }
    }

    fun stop() {
        val handle = synchronized(lock) {
            val current = accountsSubscription
            accountsSubscription = null
            current
        }
        handle?.close()
    }

    override fun observeAccounts(): Flow<AccountSnapshot> = snapshotFlow

    override fun observeUsage(provider: AccountProvider, accountId: String?): Flow<UsageSnapshot> =
        usageFlow.map { table ->
            val exact = accountId?.let { table[UsageKey(provider, it)] }
            val fallback = table[UsageKey(provider, null)]
            exact
                ?: fallback
                ?: UsageSnapshot.Unavailable(
                    providerId = provider.id,
                    accountId = accountId,
                    source = UsageSource.ORCA_ACCOUNTS_RPC,
                    fetchedAtMillis = clock(),
                    status = UsageStatus.NOT_SIGNED_IN,
                    reason = "Orca 未返回该账号的额度快照",
                )
        }

    override suspend fun refresh(provider: AccountProvider?): RuntimeResult<AccountSnapshot> {
        val result =
            transport.request(
                "accounts.list",
                buildJsonObject { put("refreshUsage", true) },
                timeoutMillis = REFRESH_TIMEOUT_MS,
            )
        return when (result) {
            is RuntimeResult.Success -> {
                val root = result.value as? JsonObject
                    ?: return RuntimeResult.Failure(
                        OrcaRpcErrors.invalidRequest("Orca accounts.list did not return an object"),
                    )
                RuntimeResult.Success(applyAccountsPayload(root))
            }
            is RuntimeResult.Failure -> result
        }
    }

    override suspend fun selectAccount(accountId: String): RuntimeResult<Unit> =
        RuntimeResult.Failure(
            RuntimeCallError.NotSupported(
                "Orca account switching is not enabled through this adapter yet",
                feature = "accountSwitching",
            ),
        )

    override suspend fun removeAccount(accountId: String): RuntimeResult<Unit> =
        RuntimeResult.Failure(
            RuntimeCallError.NotSupported(
                "Orca account removal is not enabled through this adapter yet",
                feature = "accounts.remove",
            ),
        )

    override fun authMethods(provider: AccountProvider): List<AccountAuthMethod> = emptyList()

    override suspend fun beginSignIn(
        provider: AccountProvider,
        methodId: String,
    ): RuntimeResult<AccountAuthSession> =
        RuntimeResult.Failure(
            RuntimeCallError.NotSupported(
                "Orca sign-in flows are not enabled through this adapter yet",
                feature = "accounts.signIn",
            ),
        )

    private fun handleAccountsEvent(frame: JsonElement) {
        val obj = frame as? JsonObject ?: return
        val type = obj.string("type") ?: return
        when (type) {
            "ready", "snapshot" -> {
                val payload = obj["snapshot"] as? JsonObject ?: return
                applyAccountsPayload(payload)
            }
            // delta events are ignored until the host's next full snapshot converges; no
            // partial/unverified percentage is synthesized from deltas.
            "usageDelta", "switching", "end", "error" -> Unit
        }
    }

    private fun applyAccountsPayload(root: JsonObject): AccountSnapshot {
        val parsed = OrcaAccountsNormalizer.normalize(root, backendId, clock())
        snapshotFlow.value = parsed.snapshot
        usageFlow.value = parsed.usage
        return parsed.snapshot
    }

    companion object {
        const val REFRESH_TIMEOUT_MS = 15_000L
    }
}

/** Output of normalizing an Orca `AccountsSnapshot` JSON object. */
data class ParsedAccounts(
    val snapshot: AccountSnapshot,
    val usage: Map<OrcaAccountCenterAdapter.UsageKey, UsageSnapshot>,
)

/**
 * Pure normalizer over Orca's `AccountsSnapshot` wire shape:
 * `{ codex: CodexRateLimitAccountsState, claude?, opencode?: ManagedDataAccountsState,
 *    rateLimits: { codex?, antigravity?, antigravityAccounts?, opencodeGo?, ... } }`.
 */
object OrcaAccountsNormalizer {
    fun normalize(
        root: JsonObject,
        backendId: String,
        refreshedAtMillis: Long,
    ): ParsedAccounts {
        val accounts = ArrayList<ProviderAccount>()
        val usage = LinkedHashMap<OrcaAccountCenterAdapter.UsageKey, UsageSnapshot>()
        val rateLimits = root["rateLimits"] as? JsonObject

        normalizeCodex(root["codex"] as? JsonObject, rateLimits, backendId, refreshedAtMillis, accounts, usage)
        normalizeAntigravity(rateLimits, backendId, refreshedAtMillis, accounts, usage)
        normalizeOpenCode(root["opencode"] as? JsonObject, rateLimits, backendId, refreshedAtMillis, accounts, usage)

        val activeAccounts = accounts.filter { it.isActive }
        val snapshot =
            AccountSnapshot(
                accounts = accounts,
                activeAccountId = activeAccounts.singleOrNull()?.id,
                refreshedAtMillis = refreshedAtMillis,
                backendId = backendId,
            )
        return ParsedAccounts(snapshot, usage)
    }

    private fun normalizeCodex(
        codex: JsonObject?,
        rateLimits: JsonObject?,
        backendId: String,
        fetchedAt: Long,
        accounts: MutableList<ProviderAccount>,
        usage: MutableMap<OrcaAccountCenterAdapter.UsageKey, UsageSnapshot>,
    ) {
        val providerLimits = rateLimits?.get("codex") as? JsonObject
        val activeId = codex?.string("activeAccountId")
        val managed = (codex?.get("accounts") as? JsonArray).orEmpty()
        val planType = providerLimits?.string("planType")
        val managedAccounts = ArrayList<ProviderAccount>()
        for (element in managed) {
            val item = element as? JsonObject ?: continue
            val id = item.string("id") ?: continue
            val email = item.string("email")
            val displayName = item.string("displayName")?.takeIf { it.isNotBlank() } ?: email ?: id
            val isActive = activeId == id
            val account =
                ProviderAccount(
                    id = id,
                    provider = AccountProvider.CODEX,
                    providerId = "codex",
                    backendId = backendId,
                    displayName = displayName,
                    accountLabel = email,
                    planLabel = if (isActive) planType?.takeIf { it.isNotBlank() } else null,
                    authState = AuthState.CONNECTED,
                    authMethod = null,
                    switchMode = AccountSwitchMode.ISOLATED_PARALLEL,
                    isActive = isActive,
                    canAdd = false,
                    canRemove = false,
                    lastVerifiedAtMillis = item.long("lastAuthenticatedAt"),
                    issue = null,
                )
            managedAccounts += account
            accounts += account
        }
        val systemDefault = codex?.get("systemDefault") as? JsonObject
        val defaultActive = activeId == null
        if (systemDefault != null || managedAccounts.isEmpty() && codex != null) {
            val hasAuth = systemDefault?.boolean("hasAuth") == true
            val authKind = systemDefault?.string("authKind")
            val email = systemDefault?.string("email")
            val defaultId = "codex-system-default"
            val account =
                ProviderAccount(
                    id = defaultId,
                    provider = AccountProvider.CODEX,
                    providerId = "codex",
                    backendId = backendId,
                    displayName = email?.takeIf { it.isNotBlank() } ?: "System default",
                    accountLabel = email,
                    planLabel = if (defaultActive && (hasAuth || managedAccounts.isEmpty())) planType else null,
                    authState = if (hasAuth) AuthState.CONNECTED else AuthState.SIGNED_OUT,
                    authMethod = authKind?.takeIf { it != "none" },
                    switchMode = AccountSwitchMode.SHARED_LOGIN_NEW_SESSIONS,
                    isActive = defaultActive,
                    canAdd = false,
                    canRemove = false,
                    lastVerifiedAtMillis = fetchedAt,
                    issue = null,
                )
            accounts += account
        }

        // Active usage is keyed by the active managed account, or system default when none is
        // selected. `null` is the provider-level convenience key for the active reading.
        val targetId = activeId ?: "codex-system-default"
        parseRateLimits(providerLimits, AccountProvider.CODEX, targetId, fetchedAt)?.let { snapshot ->
            usage[OrcaAccountCenterAdapter.UsageKey(AccountProvider.CODEX, targetId)] = snapshot
            usage[OrcaAccountCenterAdapter.UsageKey(AccountProvider.CODEX, null)] = snapshot
        }
        // Inactive managed accounts may carry cached readings; expose only those the host sent.
        val inactive = (rateLimits?.get("inactiveCodexAccounts") as? JsonArray).orEmpty()
        for (element in inactive) {
            val item = element as? JsonObject ?: continue
            val id = item.string("accountId") ?: continue
            val reading = item["rateLimits"] as? JsonObject
            val updatedAt = item.long("updatedAt") ?: fetchedAt
            val snapshot = parseRateLimits(reading, AccountProvider.CODEX, id, updatedAt)
            if (snapshot != null) {
                usage[OrcaAccountCenterAdapter.UsageKey(AccountProvider.CODEX, id)] = snapshot
            }
        }
    }

    private fun normalizeAntigravity(
        rateLimits: JsonObject?,
        backendId: String,
        fetchedAt: Long,
        accounts: MutableList<ProviderAccount>,
        usage: MutableMap<OrcaAccountCenterAdapter.UsageKey, UsageSnapshot>,
    ) {
        if (rateLimits == null) return
        val saved = (rateLimits["antigravityAccounts"] as? JsonArray).orEmpty()
        val activeProviderReading = rateLimits["antigravity"] as? JsonObject
        var activeAccountId: String? = null
        if (saved.isNotEmpty()) {
            for (element in saved) {
                val item = element as? JsonObject ?: continue
                val id = item.string("accountId") ?: continue
                val email = item.string("email")
                val displayName = item.string("displayName")?.takeIf { it.isNotBlank() } ?: email ?: id
                val reading = item["rateLimits"] as? JsonObject
                val isActive = item.boolean("active") == true || item.boolean("selected") == true
                if (isActive && activeAccountId == null) activeAccountId = id
                accounts +=
                    ProviderAccount(
                        id = id,
                        provider = AccountProvider.ANTIGRAVITY,
                        providerId = "antigravity",
                        backendId = backendId,
                        displayName = displayName,
                        accountLabel = email,
                        planLabel = null,
                        authState = antigravityAuthState(reading),
                        authMethod = null,
                        switchMode = AccountSwitchMode.SHARED_LOGIN_NEW_SESSIONS,
                        isActive = isActive,
                        canAdd = false,
                        canRemove = false,
                        lastVerifiedAtMillis = fetchedAt,
                        issue = null,
                    )
                val snapshot = parseRateLimits(reading, AccountProvider.ANTIGRAVITY, id, fetchedAt)
                if (snapshot != null) {
                    usage[OrcaAccountCenterAdapter.UsageKey(AccountProvider.ANTIGRAVITY, id)] = snapshot
                    if (isActive) {
                        usage[OrcaAccountCenterAdapter.UsageKey(AccountProvider.ANTIGRAVITY, null)] = snapshot
                    }
                }
            }
        } else if (activeProviderReading != null) {
            val metadataAccount = (activeProviderReading["usageMetadata"] as? JsonObject)?.get("account") as? JsonObject
            val id = metadataAccount?.string("id")?.takeIf { it.isNotBlank() } ?: "antigravity-active"
            val email = metadataAccount?.string("email")
            activeAccountId = id
            accounts +=
                ProviderAccount(
                    id = id,
                    provider = AccountProvider.ANTIGRAVITY,
                    providerId = "antigravity",
                    backendId = backendId,
                    displayName = email ?: "Antigravity",
                    accountLabel = email,
                    planLabel = null,
                    authState = antigravityAuthState(activeProviderReading),
                    authMethod = null,
                    switchMode = AccountSwitchMode.SHARED_LOGIN_NEW_SESSIONS,
                    isActive = true,
                    canAdd = false,
                    canRemove = false,
                    lastVerifiedAtMillis = fetchedAt,
                    issue = null,
                )
            val snapshot = parseRateLimits(activeProviderReading, AccountProvider.ANTIGRAVITY, id, fetchedAt)
            if (snapshot != null) {
                usage[OrcaAccountCenterAdapter.UsageKey(AccountProvider.ANTIGRAVITY, id)] = snapshot
                usage[OrcaAccountCenterAdapter.UsageKey(AccountProvider.ANTIGRAVITY, null)] = snapshot
            }
        }
        if (activeAccountId == null) {
            // An explicit saved active id might have used only `selected`.
            activeAccountId = accounts.firstOrNull { it.provider == AccountProvider.ANTIGRAVITY && it.isActive }?.id
        }
    }

    private fun antigravityAuthState(limits: JsonObject?): AuthState {
        if (limits == null) return AuthState.CONNECTED
        val metadata = limits["usageMetadata"] as? JsonObject
        val failureKind = metadata?.string("failureKind")
        if (metadata?.long("signedOutAt") != null || failureKind == "missing-credentials" || failureKind == "stale-token") {
            return AuthState.SIGNED_OUT
        }
        return when (limits.string("status")) {
            "ok", "fetching", "idle", null -> AuthState.CONNECTED
            "error" -> AuthState.ERROR
            "unavailable" -> AuthState.UNKNOWN
            else -> AuthState.UNKNOWN
        }
    }

    private fun normalizeOpenCode(
        opencode: JsonObject?,
        rateLimits: JsonObject?,
        backendId: String,
        fetchedAt: Long,
        accounts: MutableList<ProviderAccount>,
        usage: MutableMap<OrcaAccountCenterAdapter.UsageKey, UsageSnapshot>,
    ) {
        val providerLimits = rateLimits?.get("opencodeGo") as? JsonObject
        val activeId = opencode?.string("activeAccountId")
        val saved = (opencode?.get("accounts") as? JsonArray).orEmpty()
        val created = ArrayList<ProviderAccount>()
        for (element in saved) {
            val item = element as? JsonObject ?: continue
            val id = item.string("id") ?: continue
            val label = item.string("label")?.takeIf { it.isNotBlank() } ?: id
            val signedOut = item.long("signedOutAt") != null
            val isActive = activeId == id
            val account =
                ProviderAccount(
                    id = id,
                    provider = AccountProvider.OPENCODE,
                    providerId = "opencode",
                    backendId = backendId,
                    displayName = label,
                    accountLabel = label,
                    planLabel = null,
                    authState = if (signedOut) AuthState.SIGNED_OUT else AuthState.CONNECTED,
                    authMethod = null,
                    switchMode = AccountSwitchMode.SHARED_LOGIN_NEW_SESSIONS,
                    isActive = isActive,
                    canAdd = false,
                    canRemove = false,
                    lastVerifiedAtMillis = fetchedAt,
                    issue = null,
                )
            created += account
        }
        if (created.isEmpty() && opencode != null) {
            created +=
                ProviderAccount(
                    id = "opencode-default",
                    provider = AccountProvider.OPENCODE,
                    providerId = "opencode",
                    backendId = backendId,
                    displayName = "OpenCode",
                    accountLabel = null,
                    planLabel = null,
                    authState = AuthState.SIGNED_OUT,
                    authMethod = null,
                    switchMode = AccountSwitchMode.SHARED_LOGIN_NEW_SESSIONS,
                    isActive = true,
                    canAdd = false,
                    canRemove = false,
                    lastVerifiedAtMillis = fetchedAt,
                    issue = null,
                )
        } else if (created.isEmpty() && (providerLimits != null || rateLimits?.boolean("opencodeGoApiKeyConfigured") == true)) {
            val status = providerLimits?.string("status")
            val signedIn = status == "ok" || providerLimits?.get("session") != null || providerLimits?.get("weekly") != null
            created +=
                ProviderAccount(
                    id = "opencode-go",
                    provider = AccountProvider.OPENCODE,
                    providerId = "opencode-go",
                    backendId = backendId,
                    displayName = "OpenCode Go",
                    accountLabel = null,
                    planLabel = null,
                    authState = if (signedIn) AuthState.CONNECTED else AuthState.SIGNED_OUT,
                    authMethod = "api-key",
                    switchMode = AccountSwitchMode.SHARED_LOGIN_NEW_SESSIONS,
                    isActive = true,
                    canAdd = false,
                    canRemove = false,
                    lastVerifiedAtMillis = fetchedAt,
                    issue = null,
                )
        }
        accounts += created
        val activeAccount = created.firstOrNull { it.isActive } ?: created.firstOrNull()
        val targetId = activeAccount?.id ?: "opencode-go"
        val snapshot = parseRateLimits(providerLimits, AccountProvider.OPENCODE, targetId, fetchedAt)
        if (snapshot != null) {
            usage[OrcaAccountCenterAdapter.UsageKey(AccountProvider.OPENCODE, targetId)] = snapshot
            usage[OrcaAccountCenterAdapter.UsageKey(AccountProvider.OPENCODE, null)] = snapshot
        }
        // Other saved OpenCode accounts have no per-account Orca usage reading in this payload.
        for (account in created) {
            if (account.id != targetId) {
                usage[OrcaAccountCenterAdapter.UsageKey(AccountProvider.OPENCODE, account.id)] =
                    UsageSnapshot.Unavailable(
                        providerId = "opencode",
                        accountId = account.id,
                        source = UsageSource.ORCA_ACCOUNTS_RPC,
                        fetchedAtMillis = fetchedAt,
                        status = UsageStatus.STALE,
                        reason = "Orca 未缓存此账号的额度",
                    )
            }
        }
    }

    /**
     * Turns Orca `ProviderRateLimits` into MCode's normalized usage snapshot.
     * Returns null when the host omitted the provider reading entirely.
     */
    fun parseRateLimits(
        limits: JsonObject?,
        provider: AccountProvider,
        accountId: String?,
        fallbackFetchedAt: Long,
    ): UsageSnapshot? {
        if (limits == null) return null
        val providerId =
            when (provider) {
                AccountProvider.CODEX -> "codex"
                AccountProvider.ANTIGRAVITY -> "antigravity"
                AccountProvider.OPENCODE -> limits.string("provider")?.takeIf { it.isNotBlank() } ?: "opencode-go"
            }
        val updatedAt = limits.long("updatedAt") ?: fallbackFetchedAt
        val status = limits.string("status")
        val error = limits.string("error")
        val metadata = limits["usageMetadata"] as? JsonObject
        val failureKind = metadata?.string("failureKind")
        val signedOutAt = metadata?.long("signedOutAt")
        if (status == "error" || status == "unavailable" || error != null || signedOutAt != null) {
            val usageStatus =
                when {
                    signedOutAt != null || failureKind == "missing-credentials" || failureKind == "stale-token" ->
                        UsageStatus.NOT_SIGNED_IN
                    failureKind == "no-subscription" || failureKind == "usage-unavailable" ||
                        metadata?.boolean("apiKeyBilling") == true || metadata?.boolean("unsupportedUsage") == true ->
                        UsageStatus.NOT_SUPPORTED
                    failureKind == "network" || failureKind == "rate-limited" || failureKind == "server" -> UsageStatus.STALE
                    else -> UsageStatus.ERROR
                }
            return UsageSnapshot.Unavailable(
                providerId = providerId,
                accountId = accountId,
                source = UsageSource.ORCA_ACCOUNTS_RPC,
                fetchedAtMillis = updatedAt,
                status = usageStatus,
                reason = OrcaRpcErrors.safeText(error ?: failureKind ?: "Orca usage status=$status"),
            )
        }

        val windows = ArrayList<UsageWindow>()
        windows.addWindow(limits["session"], "session", "5 小时窗口", UsageWindowKind.FIVE_HOUR, providerId)
        windows.addWindow(limits["weekly"], "weekly", "每周窗口", UsageWindowKind.WEEKLY, providerId)
        windows.addWindow(limits["fableWeekly"], "fable-weekly", "每周窗口（Fable）", UsageWindowKind.WEEKLY, providerId)
        windows.addWindow(limits["monthly"], "monthly", "每月窗口", UsageWindowKind.MONTHLY, providerId)

        val groups = ArrayList<UsageGroup>()
        if (windows.isNotEmpty()) {
            groups += UsageGroup(id = "$providerId-quota", label = null, windows = windows)
        }
        val bucketGroups = LinkedHashMap<String, MutableList<UsageWindow>>()
        for (element in (limits["buckets"] as? JsonArray).orEmpty()) {
            val bucket = element as? JsonObject ?: continue
            val used = bucket.number("usedPercent") ?: continue
            if (used !in 0f..100f) continue
            val name = bucket.string("name")?.takeIf { it.isNotBlank() } ?: "bucket"
            val group = bucket.string("group")?.takeIf { it.isNotBlank() } ?: name
            val windowName = bucket.string("windowName")
            val kind = usageKindForMinutes(bucket.number("windowMinutes")?.toInt())
            val window =
                UsageWindow(
                    id = bucket.string("id")?.takeIf { it.isNotBlank() } ?: "$providerId:$name",
                    label = windowName ?: name,
                    kind = kind,
                    usedPercent = used,
                    resetsAtEpochSeconds = bucket.long("resetsAt")?.let { it / 1000L },
                    limitReached = if (used >= 100f) true else null,
                    scopeLabel = bucket.string("group"),
                )
            bucketGroups.getOrPut(group) { ArrayList() } += window
        }
        for ((group, groupWindows) in bucketGroups) {
            groups += UsageGroup(id = "$providerId-bucket:$group", label = group, windows = groupWindows)
        }

        if (groups.isEmpty()) {
            return UsageSnapshot.Unavailable(
                providerId = providerId,
                accountId = accountId,
                source = UsageSource.ORCA_ACCOUNTS_RPC,
                fetchedAtMillis = updatedAt,
                status = if (status == "fetching" || status == "idle") UsageStatus.STALE else UsageStatus.NOT_SUPPORTED,
                reason =
                    when (status) {
                        "fetching", "idle" -> "Orca 尚未完成额度读取"
                        else -> "Orca 未返回该服务商的额度窗口"
                    },
            )
        }
        return UsageSnapshot.Available(
            providerId = providerId,
            accountId = accountId,
            source = UsageSource.ORCA_ACCOUNTS_RPC,
            fetchedAtMillis = updatedAt,
            groups = groups,
            balance = parseBalance(limits["extraUsage"]),
        )
    }

    private fun MutableList<UsageWindow>.addWindow(
        element: JsonElement?,
        id: String,
        label: String,
        kind: UsageWindowKind,
        providerId: String,
    ) {
        val obj = element as? JsonObject ?: return
        val used = obj.number("usedPercent") ?: return
        if (used !in 0f..100f) return
        add(
            UsageWindow(
                id = "$providerId:$id",
                label = label,
                kind = kind,
                usedPercent = used,
                resetsAtEpochSeconds = obj.long("resetsAt")?.let { it / 1000L },
                limitReached = if (used >= 100f) true else null,
                scopeLabel = null,
            ),
        )
    }

    private fun parseBalance(element: JsonElement?): MoneyBalance? {
        val obj = element as? JsonObject ?: return null
        if (obj.boolean("enabled") != true) return null
        if (obj.string("unit") != "currency") return null
        val balance = obj.number("balance") ?: return null
        val currency = obj.string("currencyCode")?.takeIf { it.isNotBlank() } ?: return null
        val text = if (balance % 1f == 0f) balance.toLong().toString() else balance.toString()
        return MoneyBalance(amount = text, currency = currency)
    }

    private fun usageKindForMinutes(minutes: Int?): UsageWindowKind =
        when (minutes) {
            300 -> UsageWindowKind.FIVE_HOUR
            10_080 -> UsageWindowKind.WEEKLY
            43_200 -> UsageWindowKind.MONTHLY
            null -> UsageWindowKind.UNKNOWN
            in 1..360 -> UsageWindowKind.ROLLING
            else -> UsageWindowKind.CUSTOM
        }
}

private fun JsonObject.string(key: String): String? =
    (this[key] as? JsonPrimitive)?.takeIf { it.isString }?.content

private fun JsonObject.boolean(key: String): Boolean? =
    (this[key] as? JsonPrimitive)?.takeIf { !it.isString }?.content?.toBooleanStrictOrNull()

private fun JsonObject.long(key: String): Long? =
    (this[key] as? JsonPrimitive)?.takeIf { !it.isString }?.content?.toDoubleOrNull()?.toLong()

private fun JsonObject.number(key: String): Float? =
    (this[key] as? JsonPrimitive)?.takeIf { !it.isString }?.content?.toFloatOrNull()
