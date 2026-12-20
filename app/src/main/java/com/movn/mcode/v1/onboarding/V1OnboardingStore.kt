package com.movn.mcode.v1.onboarding

import android.content.Context
import android.content.SharedPreferences
import com.yugahashimoto.andcode.runtime.LocalAgent

/**
 * Small durable store for onboarding draft/completion state.
 *
 * Uses plain SharedPreferences because nothing here is secret; credentials and auth tokens stay in
 * the existing encrypted/guest stores owned by the business layer. Writes use commit() so a
 * force-stop right after a step change keeps the saved progress.
 */
class V1OnboardingStore(
    private val preferences: SharedPreferences,
) {
    constructor(context: Context) : this(
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE),
    )

    @Synchronized
    fun read(): V1OnboardingProgress {
        val selectedRaw = preferences.getString(KEY_SELECTED_AGENTS, null)
        val selectedIds =
            if (selectedRaw == null) {
                setOf(LocalAgent.OPEN_CODE.id)
            } else {
                decodeIds(selectedRaw)
            }
        val errors =
            LocalAgent.entries
                .mapNotNull { agent ->
                    preferences
                        .getString(keyInstallError(agent), null)
                        ?.takeIf(String::isNotBlank)
                        ?.let { agent.id to it }
                }
                .toMap()
        return V1OnboardingProgress(
            started = preferences.getBoolean(KEY_STARTED, false),
            completed = preferences.getBoolean(KEY_COMPLETED, false),
            currentStepKey =
                V1OnboardingStep.canonicalKey(
                    preferences.getString(KEY_CURRENT_STEP, V1OnboardingStep.WELCOME.key),
                ),
            selectedAgentIds = selectedIds,
            authSkippedAgentIds =
                decodeIds(preferences.getString(KEY_AUTH_SKIPPED_AGENTS, "").orEmpty()),
            permissionOutcome = preferences.getString(KEY_PERMISSION_OUTCOME, null),
            installPendingAgentIds =
                decodeIds(preferences.getString(KEY_INSTALL_PENDING_AGENTS, "").orEmpty()),
            installFailedAgentIds =
                decodeIds(preferences.getString(KEY_INSTALL_FAILED_AGENTS, "").orEmpty()),
            installErrors = errors,
            installInterrupted = preferences.getBoolean(KEY_INSTALL_INTERRUPTED, false),
            updatedAtMillis = preferences.getLong(KEY_UPDATED_AT, 0L),
        )
    }

    @Synchronized
    fun write(progress: V1OnboardingProgress): V1OnboardingProgress {
        // Persist the migrated key so legacy environment/runtime progress stays resumable.
        val stamped =
            progress.copy(
                currentStepKey = V1OnboardingStep.canonicalKey(progress.currentStepKey),
                updatedAtMillis = System.currentTimeMillis(),
            )
        val editor =
            preferences
                .edit()
                .putBoolean(KEY_STARTED, stamped.started)
                .putBoolean(KEY_COMPLETED, stamped.completed)
                .putString(KEY_CURRENT_STEP, stamped.currentStepKey)
                .putString(KEY_SELECTED_AGENTS, encodeIds(stamped.selectedAgentIds))
                .putString(KEY_AUTH_SKIPPED_AGENTS, encodeIds(stamped.authSkippedAgentIds))
                .putString(KEY_INSTALL_PENDING_AGENTS, encodeIds(stamped.installPendingAgentIds))
                .putString(KEY_INSTALL_FAILED_AGENTS, encodeIds(stamped.installFailedAgentIds))
                .putBoolean(KEY_INSTALL_INTERRUPTED, stamped.installInterrupted)
                .putLong(KEY_UPDATED_AT, stamped.updatedAtMillis)
        if (stamped.permissionOutcome == null) {
            editor.remove(KEY_PERMISSION_OUTCOME)
        } else {
            editor.putString(KEY_PERMISSION_OUTCOME, stamped.permissionOutcome)
        }
        LocalAgent.entries.forEach { agent ->
            val message = stamped.installErrors[agent.id]?.takeIf(String::isNotBlank)
            if (message == null) {
                editor.remove(keyInstallError(agent))
            } else {
                editor.putString(keyInstallError(agent), message)
            }
        }
        editor.commit()
        return stamped
    }

    @Synchronized
    fun update(transform: (V1OnboardingProgress) -> V1OnboardingProgress): V1OnboardingProgress {
        val next = transform(read())
        return write(next)
    }

    /** Test/preview helper: clears all persisted onboarding progress. */
    @Synchronized
    fun clear() {
        preferences.edit().clear().commit()
    }

    companion object {
        const val PREFS_NAME = "mcode_v1_onboarding"

        private const val KEY_STARTED = "started"
        private const val KEY_COMPLETED = "completed"
        private const val KEY_CURRENT_STEP = "current_step"
        private const val KEY_SELECTED_AGENTS = "selected_agents"
        private const val KEY_AUTH_SKIPPED_AGENTS = "auth_skipped_agents"
        private const val KEY_PERMISSION_OUTCOME = "permission_outcome"
        private const val KEY_INSTALL_PENDING_AGENTS = "install_pending_agents"
        private const val KEY_INSTALL_FAILED_AGENTS = "install_failed_agents"
        private const val KEY_INSTALL_INTERRUPTED = "install_interrupted"
        private const val KEY_UPDATED_AT = "updated_at"

        private fun keyInstallError(agent: LocalAgent): String = "install_error_${agent.id}"

        private fun encodeIds(ids: Set<String>): String =
            ids.filter { LocalAgent.fromId(it) != null }.distinct().sorted().joinToString(",")

        private fun decodeIds(raw: String): Set<String> =
            raw.split(',')
                .map(String::trim)
                .filter { it.isNotEmpty() && LocalAgent.fromId(it) != null }
                .toSet()
    }
}
