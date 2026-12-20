package com.yugahashimoto.andcode.data.settings

import android.content.Context
import android.content.SharedPreferences
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

@Serializable
data class ContinuityAttachment(
    val filename: String,
    val mime: String,
    val url: String = "",
    /** Guest workspace path preserved so a local runtime can still open the attached file. */
    val workspacePath: String? = null,
)

/** One prior message kept so a chat continued on another agent still reads as one conversation. */
@Serializable
data class ContinuityMessage(
    val id: String,
    val isUser: Boolean,
    val text: String,
    val timestamp: Long,
    val completedAt: Long? = null,
    val attachments: List<ContinuityAttachment> = emptyList(),
)

/**
 * The transcript carried into a session after an agent switch.
 *
 * [delivered] stays false until the first prompt actually sends the handoff context to the new
 * backend, so reopening the session after a failed first send still carries that context on retry.
 */
@Serializable
data class ContinuityRecord(
    val messages: List<ContinuityMessage> = emptyList(),
    val sourceLabel: String = "",
    val delivered: Boolean = false,
)

/** Where the transcript that precedes an agent switch is kept for the new session. */
interface SessionContinuityStore {
    fun load(
        runtimeId: String,
        sessionId: String,
    ): ContinuityRecord?

    fun save(
        runtimeId: String,
        sessionId: String,
        record: ContinuityRecord,
    )

    fun clear(
        runtimeId: String,
        sessionId: String,
    )
}

class SessionContinuityRepository(context: Context) : SessionContinuityStore {
    private val preferences: SharedPreferences =
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    private val json: Json =
        Json {
            ignoreUnknownKeys = true
            isLenient = true
            encodeDefaults = true
        }

    @Synchronized
    override fun load(
        runtimeId: String,
        sessionId: String,
    ): ContinuityRecord? =
        runCatching {
            preferences.getString(key(runtimeId, sessionId), null)
                ?.let { json.decodeFromString<ContinuityRecord>(it) }
        }.getOrNull()

    @Synchronized
    override fun save(
        runtimeId: String,
        sessionId: String,
        record: ContinuityRecord,
    ) {
        val trimmed = record.copy(messages = record.messages.takeLast(MAX_STORED_MESSAGES))
        if (trimmed.messages.isEmpty()) {
            clear(runtimeId, sessionId)
            return
        }
        runCatching {
            preferences.edit()
                .putString(key(runtimeId, sessionId), json.encodeToString(trimmed))
                .apply()
        }
    }

    @Synchronized
    override fun clear(
        runtimeId: String,
        sessionId: String,
    ) {
        preferences.edit().remove(key(runtimeId, sessionId)).apply()
    }

    private fun key(
        runtimeId: String,
        sessionId: String,
    ): String = "$KEY_PREFIX${runtimeId}_$sessionId"

    private companion object {
        const val PREFS_NAME = "opencode_android_session_continuity"
        const val KEY_PREFIX = "continuation_"
        const val MAX_STORED_MESSAGES = 120
    }
}

/**
 * Tracks backend session IDs that have been superseded when a user switches agents/providers
 * mid-conversation, so the drawer collapses the whole chain into a single conversation row.
 */
object SessionChainTracker {
    private const val PREFS_NAME = "mcode_session_chains"
    private const val KEY_SUPERSEDED = "superseded_ids"
    private var prefs: SharedPreferences? = null
    private val _supersededIds = MutableStateFlow<Set<String>>(emptySet())
    val supersededIds: StateFlow<Set<String>> = _supersededIds.asStateFlow()

    /** Hook registered by the app shell to physically delete the replaced backend session. */
    @Volatile
    var onDeleteSuperseded: (suspend (oldRuntimeId: String?, oldSessionId: String) -> Unit)? = null

    @Synchronized
    fun init(context: Context) {
        if (prefs != null) return
        val p = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        prefs = p
        _supersededIds.value = p.getStringSet(KEY_SUPERSEDED, emptySet())?.toSet().orEmpty()
    }

    @Synchronized
    fun markSuperseded(oldSessionId: String?) {
        val id = oldSessionId?.takeIf { it.isNotBlank() } ?: return
        val next = _supersededIds.value + id
        _supersededIds.value = next
        prefs?.edit()?.putStringSet(KEY_SUPERSEDED, next)?.apply()
    }

    /** Forgets a tombstone once the superseded session has truly been deleted. */
    @Synchronized
    fun forget(sessionId: String?) {
        val id = sessionId?.takeIf { it.isNotBlank() } ?: return
        val current = _supersededIds.value
        if (id !in current) return
        val next = current - id
        _supersededIds.value = next
        prefs?.edit()?.putStringSet(KEY_SUPERSEDED, next)?.apply()
    }

    suspend fun supersedeAndDelete(
        oldRuntimeId: String?,
        oldSessionId: String?,
    ) {
        val id = oldSessionId?.takeIf { it.isNotBlank() } ?: return
        markSuperseded(id)
        runCatching { onDeleteSuperseded?.invoke(oldRuntimeId, id) }
    }
}
