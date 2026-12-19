package com.yugahashimoto.andcode.runtime.local

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonObject
import java.io.File

/** Subscription provider for OpenCode Go. */
internal const val OPENCODE_GO_PROVIDER_ID = "opencode-go"

/** Legacy pay-as-you-go provider that shares the same OpenCode personal API key. */
internal const val LEGACY_OPENCODE_PROVIDER_ID = "opencode"

private const val OPENCODE_AUTH_RELATIVE_PATH = "root/.local/share/opencode/auth.json"

/**
 * The OpenCode personal API key used for OpenCode Go.
 *
 * The key may live in the app's managed credential store (under either `opencode-go` or the legacy
 * `opencode` id) or only in the guest's `auth.json` from an earlier sign-in. Exposing it through
 * `OPENCODE_API_KEY` is what makes the official CLI load the `opencode-go` provider catalog.
 */
internal fun openCodeGoApiKey(
    rootfs: File?,
    credentials: Map<String, String> = emptyMap(),
): String? {
    credentials[OPENCODE_GO_PROVIDER_ID]?.trim()?.takeIf { it.isNotEmpty() }?.let { return it }
    credentials[LEGACY_OPENCODE_PROVIDER_ID]?.trim()?.takeIf { it.isNotEmpty() }?.let { return it }
    val authFile = rootfs?.let { File(it, OPENCODE_AUTH_RELATIVE_PATH) } ?: return null
    if (!authFile.isFile) return null
    return runCatching {
        val entries = Json.parseToJsonElement(authFile.readText()).jsonObject
        listOf(OPENCODE_GO_PROVIDER_ID, LEGACY_OPENCODE_PROVIDER_ID).firstNotNullOfOrNull { id ->
            val entry = entries[id] as? JsonObject ?: return@firstNotNullOfOrNull null
            val key = (entry["key"] as? JsonPrimitive)?.contentOrNull?.trim()
            key?.takeIf { it.isNotEmpty() }
        }
    }.getOrNull()
}
