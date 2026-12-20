package com.yugahashimoto.andcode.runtime.local

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonObject
import java.io.File

/** Subscription provider for OpenCode Go. */
internal const val OPENCODE_GO_PROVIDER_ID = "opencode-go"

private const val OPENCODE_AUTH_RELATIVE_PATH = "root/.local/share/opencode/auth.json"

/**
 * The OpenCode personal API key used for OpenCode Go from the app's managed credential store or
 * the guest's `auth.json`. Exposing it through `OPENCODE_API_KEY` lets the official CLI load the
 * `opencode-go` provider catalog.
 */
internal fun openCodeGoApiKey(
    rootfs: File?,
    credentials: Map<String, String> = emptyMap(),
): String? {
    credentials[OPENCODE_GO_PROVIDER_ID]?.trim()?.takeIf { it.isNotEmpty() }?.let { return it }
    val authFile = rootfs?.let { File(it, OPENCODE_AUTH_RELATIVE_PATH) } ?: return null
    if (!authFile.isFile) return null
    return runCatching {
        val entries = Json.parseToJsonElement(authFile.readText()).jsonObject
        val entry = entries[OPENCODE_GO_PROVIDER_ID] as? JsonObject ?: return@runCatching null
        val key = (entry["key"] as? JsonPrimitive)?.contentOrNull?.trim()
        key?.takeIf { it.isNotEmpty() }
    }.getOrNull()
}
