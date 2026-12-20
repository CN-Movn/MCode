package com.movn.mcode.runtime.orca

import com.movn.mcode.core.model.AccountProvider
import com.movn.mcode.core.model.AccountSwitchMode
import com.movn.mcode.core.model.AuthState
import com.movn.mcode.core.model.UsageSnapshot
import com.movn.mcode.core.model.UsageStatus
import com.movn.mcode.core.model.UsageWindowKind
import com.movn.mcode.runtime.api.RuntimeCallError
import com.movn.mcode.runtime.api.RuntimeResult
import java.util.Base64
import java.util.concurrent.CopyOnWriteArrayList
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import okhttp3.OkHttpClient
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class OrcaAccountCenterAdapterTest {
    private val token = "tok-accounts"
    private val desktopPublicKeyB64 =
        Base64.getEncoder().encodeToString(TestOrcaCrypto.keyPairFromSecret(ByteArray(32) { 1 }).publicKey())
    private val servers = ArrayList<MockWebServer>()
    private val clients = ArrayList<OrcaRpcClient>()

    @After
    fun tearDown() {
        clients.forEach { runCatching { it.close() } }
        servers.forEach { runCatching { it.shutdown() } }
    }

    private val fixtureJson =
        """
        {
          "claude": { "accounts": [ { "id": "claude-1", "email": "c@example.com", "authMethod": "subscription-oauth" } ], "activeAccountId": null },
          "codex": {
            "accounts": [
              { "id": "codex-1", "email": "a@example.com", "displayName": "Work", "lastAuthenticatedAt": 1000 },
              { "id": "codex-2", "email": "b@example.com", "lastAuthenticatedAt": 2000, "signedOutAt": 2500 }
            ],
            "activeAccountId": "codex-1",
            "systemDefault": { "hasAuth": true, "authKind": "oauth", "email": "sys@example.com" }
          },
          "opencode": {
            "accounts": [ { "id": "oc-1", "label": "Go Main", "integrations": [], "createdAt": 1 } ],
            "activeAccountId": "oc-1"
          },
          "devin": { "accounts": [], "activeAccountId": null },
          "rateLimits": {
            "codex": {
              "provider": "codex",
              "session": { "usedPercent": 25, "windowMinutes": 300, "resetsAt": 1700000000000, "resetDescription": null },
              "weekly": { "usedPercent": 40, "windowMinutes": 10080, "resetsAt": 1700600000000, "resetDescription": null },
              "monthly": null,
              "planType": "plus",
              "updatedAt": 1700000100000,
              "error": null,
              "status": "ok"
            },
            "antigravity": null,
            "antigravityAccounts": [
              {
                "accountId": "ag-1", "email": "g@example.com", "displayName": "Personal", "active": true, "selected": true,
                "rateLimits": {
                  "provider": "antigravity",
                  "session": null, "weekly": null, "monthly": null,
                  "buckets": [
                    { "id": "gemini-5h", "name": "Gemini 5h", "group": "Gemini", "usedPercent": 12.5, "windowMinutes": 300, "resetsAt": 1700000000000 },
                    { "id": "claude-wk", "name": "Claude weekly", "group": "Claude and GPT", "usedPercent": 55, "windowMinutes": 10080, "resetsAt": 1700600000000 }
                  ],
                  "updatedAt": 1700000200000, "error": null, "status": "ok"
                }
              },
              { "accountId": "ag-2", "email": "h@example.com", "active": false, "selected": false, "rateLimits": null }
            ],
            "opencodeGo": {
              "provider": "opencode-go",
              "session": null, "weekly": null,
              "monthly": { "usedPercent": 10, "windowMinutes": 43200, "resetsAt": 1701000000000, "resetDescription": null },
              "updatedAt": 1700000300000, "error": null, "status": "ok"
            },
            "opencodeGoApiKeyConfigured": true
          }
        }
        """.trimIndent()

    private fun fixture(): JsonObject = Json.parseToJsonElement(fixtureJson) as JsonObject

    @Test
    fun normalizerMapsOnlyMcCodeProvidersWithRealFieldsAndUsageWindows() {
        val parsed = OrcaAccountsNormalizer.normalize(fixture(), backendId = "orca-local", refreshedAtMillis = 1234L)
        val snapshot = parsed.snapshot
        assertEquals("orca-local", snapshot.backendId)
        assertEquals(1234L, snapshot.refreshedAtMillis)
        assertEquals(6, snapshot.accounts.size)
        assertFalse(snapshot.accounts.any { it.providerId == "claude" || it.providerId == "devin" })

        val codex1 = snapshot.accounts.first { it.id == "codex-1" }
        assertEquals(AccountProvider.CODEX, codex1.provider)
        assertEquals("Work", codex1.displayName)
        assertEquals("a@example.com", codex1.accountLabel)
        assertEquals("plus", codex1.planLabel)
        assertEquals(AuthState.CONNECTED, codex1.authState)
        assertEquals(AccountSwitchMode.ISOLATED_PARALLEL, codex1.switchMode)
        assertTrue(codex1.isActive)
        assertFalse(codex1.canAdd)
        assertFalse(codex1.canRemove)
        assertEquals(1000L, codex1.lastVerifiedAtMillis)

        val codex2 = snapshot.accounts.first { it.id == "codex-2" }
        assertNull("inactive accounts must not inherit active plan label", codex2.planLabel)
        assertFalse(codex2.isActive)
        val systemDefault = snapshot.accounts.first { it.id == "codex-system-default" }
        assertFalse(systemDefault.isActive)
        assertEquals("sys@example.com", systemDefault.accountLabel)
        assertNull(systemDefault.planLabel)

        val ag1 = snapshot.accounts.first { it.id == "ag-1" }
        assertEquals(AccountProvider.ANTIGRAVITY, ag1.provider)
        assertEquals(AccountSwitchMode.SHARED_LOGIN_NEW_SESSIONS, ag1.switchMode)
        assertTrue(ag1.isActive)
        assertNull(ag1.planLabel)
        assertFalse(snapshot.accounts.first { it.id == "ag-2" }.isActive)

        val oc1 = snapshot.accounts.first { it.id == "oc-1" }
        assertEquals(AccountProvider.OPENCODE, oc1.provider)
        assertEquals("Go Main", oc1.displayName)
        assertTrue(oc1.isActive)
        assertEquals(AccountSwitchMode.SHARED_LOGIN_NEW_SESSIONS, oc1.switchMode)
        assertNull("multiple providers active cannot be represented as one global active id", snapshot.activeAccountId)

        val codexUsage =
            parsed.usage[OrcaAccountCenterAdapter.UsageKey(AccountProvider.CODEX, "codex-1")] as UsageSnapshot.Available
        assertEquals(1700000100000L, codexUsage.fetchedAtMillis)
        val codexWindows = codexUsage.groups.single().windows
        assertEquals(2, codexWindows.size)
        assertEquals(UsageWindowKind.FIVE_HOUR, codexWindows[0].kind)
        assertEquals(25f, codexWindows[0].usedPercent)
        assertEquals(1700000000L, codexWindows[0].resetsAtEpochSeconds)
        assertEquals(UsageWindowKind.WEEKLY, codexWindows[1].kind)
        assertEquals(40f, codexWindows[1].usedPercent)
        assertNull("remaining must stay null when source only provides usedPercent", codexWindows[0].remainingPercent)
        assertEquals(codexUsage, parsed.usage[OrcaAccountCenterAdapter.UsageKey(AccountProvider.CODEX, null)])

        val agUsage =
            parsed.usage[OrcaAccountCenterAdapter.UsageKey(AccountProvider.ANTIGRAVITY, "ag-1")] as UsageSnapshot.Available
        assertEquals(2, agUsage.groups.size)
        assertEquals("Gemini", agUsage.groups[0].label)
        assertEquals(UsageWindowKind.FIVE_HOUR, agUsage.groups[0].windows.single().kind)
        assertEquals(12.5f, agUsage.groups[0].windows.single().usedPercent)
        assertEquals("Claude and GPT", agUsage.groups[1].label)
        assertEquals(UsageWindowKind.WEEKLY, agUsage.groups[1].windows.single().kind)

        val ocUsage =
            parsed.usage[OrcaAccountCenterAdapter.UsageKey(AccountProvider.OPENCODE, "oc-1")] as UsageSnapshot.Available
        assertEquals("opencode-go", ocUsage.providerId)
        assertEquals(UsageWindowKind.MONTHLY, ocUsage.groups.single().windows.single().kind)
    }

    @Test
    fun unavailableAndErrorReadingsStayUnavailableWithoutFabricatedPercentages() {
        val root = fixture()
        val rateLimits = root["rateLimits"] as JsonObject
        val codexLimits =
            Json.parseToJsonElement(
                """{"provider":"codex","session":null,"weekly":null,"monthly":null,"planType":null,"updatedAt":1700000100000,"error":"not signed in","status":"error","usageMetadata":{"failureKind":"missing-credentials"}}""",
            ) as JsonObject
        val updatedRateLimits =
            JsonObject(
                rateLimits + mapOf(
                    "codex" to codexLimits,
                    "antigravityAccounts" to JsonArray(emptyList()),
                    "antigravity" to
                        Json.parseToJsonElement(
                            """{"provider":"antigravity","session":null,"weekly":null,"monthly":null,"updatedAt":1700000200000,"error":"usage endpoint unsupported","status":"unavailable","usageMetadata":{"failureKind":"no-subscription"}}""",
                        ),
                ),
            )
        val updatedRoot = JsonObject(root + mapOf("rateLimits" to updatedRateLimits))
        val parsed = OrcaAccountsNormalizer.normalize(updatedRoot, "orca-local", 999L)

        val codex = parsed.usage[OrcaAccountCenterAdapter.UsageKey(AccountProvider.CODEX, "codex-1")] as UsageSnapshot.Unavailable
        assertEquals(UsageStatus.NOT_SIGNED_IN, codex.status)
        assertEquals("not signed in", codex.reason)
        assertEquals("orca-local", parsed.snapshot.accounts.first { it.id == "codex-1" }.backendId)
        assertNull("null planType must remain null", parsed.snapshot.accounts.first { it.id == "codex-1" }.planLabel)

        val antigravity =
            parsed.usage[OrcaAccountCenterAdapter.UsageKey(AccountProvider.ANTIGRAVITY, "antigravity-active")] as UsageSnapshot.Unavailable
        assertEquals(UsageStatus.NOT_SUPPORTED, antigravity.status)
        assertEquals("usage endpoint unsupported", antigravity.reason)

        // Malformed/irrelevant snapshots do not crash and do not invent accounts or usage.
        val empty = OrcaAccountsNormalizer.normalize(JsonObject(emptyMap()), "orca-local", 1L)
        assertTrue(empty.snapshot.accounts.isEmpty())
        assertTrue(empty.usage.isEmpty())
        val unknownOnly =
            OrcaAccountsNormalizer.normalize(
                Json.parseToJsonElement("""{"claude":{"accounts":[{"id":"c1","email":"c@example.com"}],"activeAccountId":"c1"}}""") as JsonObject,
                "orca-local",
                2L,
            )
        assertTrue(unknownOnly.snapshot.accounts.isEmpty())
    }

    @Test
    fun openCodeGoDefaultAccountComesFromConfiguredFlagAndUsage() {
        val root =
            Json.parseToJsonElement(
                """{
                  "codex": null,
                  "rateLimits": {
                    "codex": null,
                    "opencodeGo": {
                      "provider": "opencode-go",
                      "session": { "usedPercent": 5, "windowMinutes": 300, "resetsAt": null, "resetDescription": null },
                      "weekly": { "usedPercent": 25, "windowMinutes": 10080, "resetsAt": null, "resetDescription": null },
                      "updatedAt": 1700000300000, "error": null, "status": "ok"
                    },
                    "opencodeGoApiKeyConfigured": true
                  }
                }""",
            ) as JsonObject
        val parsed = OrcaAccountsNormalizer.normalize(root, "orca-local", 10L)
        val account = parsed.snapshot.accounts.single()
        assertEquals("opencode-go", account.id)
        assertEquals(AccountProvider.OPENCODE, account.provider)
        assertEquals(AuthState.CONNECTED, account.authState)
        assertEquals("api-key", account.authMethod)
        assertTrue(account.isActive)
        val usage = parsed.usage[OrcaAccountCenterAdapter.UsageKey(AccountProvider.OPENCODE, "opencode-go")] as UsageSnapshot.Available
        assertEquals(listOf(UsageWindowKind.FIVE_HOUR, UsageWindowKind.WEEKLY), usage.groups.single().windows.map { it.kind })
        assertEquals(5f, usage.groups.single().windows[0].usedPercent)
    }

    @Test
    fun adapterRefreshAndSubscriptionUseRealRpcAndUnknownOperationsAreExplicit()
        = runBlocking {
            withTimeout(10_000) {
                val fake = FakeOrcaServer(expectedToken = token)
                val refreshedFixture = fixture()
                val secondSnapshot =
                    Json.parseToJsonElement(
                        """{
                          "codex": { "accounts": [], "activeAccountId": null, "systemDefault": { "hasAuth": false, "authKind": "none", "email": null } },
                          "rateLimits": { "codex": { "provider": "codex", "session": null, "weekly": null, "monthly": null, "planType": null, "updatedAt": 1700000400000, "error": null, "status": "idle" } }
                        }""",
                    ) as JsonObject
                val listParams = CopyOnWriteArrayList<JsonObject>()
                fake.respond = { connection, request ->
                    val id = request.string("id")!!
                    when (request.string("method")) {
                        "accounts.list" -> {
                            listParams += request["params"] as JsonObject
                            connection.sendOk(id, refreshedFixture)
                        }
                        "accounts.subscribe" -> {
                            connection.sendOk(
                                id,
                                buildJsonObject {
                                    put("type", "ready")
                                    put("subscriptionId", "sub-acc")
                                    put("snapshot", secondSnapshot)
                                },
                                streaming = true,
                            )
                        }
                        else -> connection.sendError(id, "method_not_found", "no")
                    }
                }
                val server = MockWebServer().also { servers += it; it.start() }
                server.enqueue(MockResponse().withWebSocketUpgrade(fake))
                val client =
                    OrcaRpcClient(
                        allowlist = OrcaMethodAllowlist.product(),
                        crypto = TestOrcaCrypto(),
                        okHttpClient =
                            OkHttpClient.Builder()
                                .connectTimeout(1, java.util.concurrent.TimeUnit.SECONDS)
                                .readTimeout(0, java.util.concurrent.TimeUnit.MILLISECONDS)
                                .build(),
                    ).also { clients += it }
                val json = buildJsonObject {
                    put("v", 2)
                    put("endpoint", "ws://127.0.0.1:1")
                    put("deviceToken", token)
                    put("publicKeyB64", desktopPublicKeyB64)
                    put("pairedDeviceId", "device-1")
                    put("scope", "runtime")
                }.toString()
                val code = Base64.getUrlEncoder().withoutPadding().encodeToString(json.toByteArray())
                val pairing = (OrcaPairingCode.parse("orca://pair?code=$code") as OrcaPairingParseResult.Success).pairing
                val connected = client.connect(pairing, "ws://${server.hostName}:${server.port}/", 2000)
                assertTrue(connected is RuntimeResult.Success)

                var now = 5000L
                val adapter = OrcaAccountCenterAdapter(DirectOrcaTransport(client), "orca-local", clock = { now })
                val refresh = adapter.refresh()
                assertTrue(refresh is RuntimeResult.Success)
                assertEquals("""{"refreshUsage":true}""", listParams.single().toString())
                val refreshed = (refresh as RuntimeResult.Success).value
                assertEquals(6, refreshed.accounts.size)
                assertEquals(5000L, refreshed.refreshedAtMillis)
                val usage = withTimeout(2000) { adapter.observeUsage(AccountProvider.CODEX, "codex-1").first() }
                assertTrue(usage is UsageSnapshot.Available)

                // Subscription replaces the cache with host "ready" + snapshot (converged, no delta math).
                now = 6000L
                val handle = adapter.start()
                assertFalse(handle.isClosed)
                val latest = withTimeout(2000) { adapter.observeAccounts().first { it.refreshedAtMillis == 6000L } }
                assertEquals(1, latest.accounts.size)
                assertEquals(AuthState.SIGNED_OUT, latest.accounts.single().authState)
                adapter.stop()
                assertTrue(handle.isClosed)

                // Unwired account mutations/sign-in are explicit NotSupported, never silent success.
                val select = adapter.selectAccount("codex-1")
                assertTrue((select as RuntimeResult.Failure).error is RuntimeCallError.NotSupported)
                assertTrue((adapter.removeAccount("codex-1") as RuntimeResult.Failure).error is RuntimeCallError.NotSupported)
                assertTrue(
                    (adapter.beginSignIn(AccountProvider.CODEX, "oauth") as RuntimeResult.Failure).error
                        is RuntimeCallError.NotSupported,
                )
                assertTrue(adapter.authMethods(AccountProvider.CODEX).isEmpty())
                assertNotNull(adapter.snapshot.value)
                client.close()
            }
        }
}
