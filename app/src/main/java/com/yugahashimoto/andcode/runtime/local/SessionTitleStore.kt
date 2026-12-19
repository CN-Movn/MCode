package com.yugahashimoto.andcode.runtime.local

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import java.io.File

/**
 * App-owned custom session titles, keyed by the runtime's own session id.
 *
 * A title written here is the user's explicit choice (or one carried over when a chat moves to a
 * new runtime). Runtime-generated titles are never stored, so list/session refreshes and automatic
 * title updates can let the stored title win instead of replacing it.
 */
internal class SessionTitleStore(private val file: File) {
    private val lock = Any()

    fun all(): Map<String, String> = synchronized(lock) { readLocked() }

    fun get(sessionId: String): String? = synchronized(lock) { readLocked()[sessionId] }

    fun set(
        sessionId: String,
        title: String,
    ) = synchronized(lock) {
        val next = readLocked().toMutableMap().apply { put(sessionId, title) }
        writeLocked(next)
    }

    fun remove(sessionId: String): Boolean =
        synchronized(lock) {
            val current = readLocked()
            if (sessionId !in current) return false
            writeLocked(current - sessionId)
            true
        }

    private fun readLocked(): Map<String, String> {
        if (!file.isFile) return emptyMap()
        return runCatching {
            val obj = Json.parseToJsonElement(file.readText()) as? JsonObject ?: return emptyMap()
            obj.mapNotNull { (key, value) ->
                (value as? JsonPrimitive)?.contentOrNull?.let { key to it }
            }.toMap()
        }.getOrDefault(emptyMap())
    }

    private fun writeLocked(entries: Map<String, String>) {
        file.parentFile?.mkdirs()
        val obj = JsonObject(entries.mapValues { JsonPrimitive(it.value) })
        val tmp = File(file.parentFile, file.name + ".tmp")
        tmp.writeText(obj.toString())
        if (!tmp.renameTo(file)) {
            file.writeText(tmp.readText())
            tmp.delete()
        }
    }
}
