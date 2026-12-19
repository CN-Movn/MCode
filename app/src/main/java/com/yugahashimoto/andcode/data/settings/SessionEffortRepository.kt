package com.yugahashimoto.andcode.data.settings

import android.content.Context
import android.content.SharedPreferences
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

/** An absent record leaves the backend alone. A saved null variant explicitly asks for the model default. */
@Serializable
data class SessionEffort(
    val providerId: String,
    val modelId: String,
    val variant: String?,
)

/**
 * The last model/thinking/fast-mode selection made on one runtime.
 *
 * Remembered per runtime rather than globally: choosing a model on OpenCode must not overwrite
 * the model remembered for Codex. Nullable fields keep the record usable even when the user
 * only toggled fast mode before a model was chosen; an explicit null [fastMode] means "follow the
 * model's own fast default" once a runtime record exists.
 */
@Serializable
data class RuntimeSelectionMemory(
    val providerId: String? = null,
    val modelId: String? = null,
    val variant: String? = null,
    val fastMode: Boolean? = null,
)

class SessionEffortRepository(
    private val preferences: SharedPreferences,
) {
    constructor(context: Context) : this(context.getSharedPreferences("andcode_session_effort", Context.MODE_PRIVATE))

    fun load(
        runtimeId: String,
        sessionId: String,
    ): SessionEffort? =
        runCatching {
            preferences.getString(key(runtimeId, sessionId), null)?.let { Json.decodeFromString<SessionEffort>(it) }
        }.getOrNull()

    fun save(
        runtimeId: String,
        sessionId: String,
        effort: SessionEffort,
    ) {
        preferences.edit().putString(key(runtimeId, sessionId), Json.encodeToString(effort)).apply()
    }

    fun clear(
        runtimeId: String,
        sessionId: String,
    ) {
        preferences.edit().remove(key(runtimeId, sessionId)).apply()
    }

    fun loadRuntime(runtimeId: String): RuntimeSelectionMemory? =
        runCatching {
            preferences.getString(runtimeKey(runtimeId), null)
                ?.let { Json.decodeFromString<RuntimeSelectionMemory>(it) }
        }.getOrNull()

    fun saveRuntime(
        runtimeId: String,
        selection: RuntimeSelectionMemory,
    ) {
        preferences.edit().putString(runtimeKey(runtimeId), Json.encodeToString(selection)).apply()
    }

    fun clearRuntime(runtimeId: String) {
        preferences.edit().remove(runtimeKey(runtimeId)).apply()
    }

    // Either id may contain a separator, especially on a remote server.
    private fun key(
        runtimeId: String,
        sessionId: String,
    ): String = "${runtimeId.length}:$runtimeId$sessionId"

    companion object {
        private const val RUNTIME_PREFIX = "runtime:"

        private fun runtimeKey(runtimeId: String): String = "$RUNTIME_PREFIX${runtimeId.length}:$runtimeId"
    }
}
