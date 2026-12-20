package com.yugahashimoto.andcode.data.schedule

import android.content.Context
import android.content.SharedPreferences
import com.yugahashimoto.andcode.R
import com.yugahashimoto.andcode.data.security.EncryptedPreferences
import com.yugahashimoto.andcode.data.security.InMemorySharedPreferences
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

/**
 * Persists schedules and their run history.
 *
 * The prompt can contain code or configuration, so it lives in the same encrypted
 * preferences family as the other app secrets.
 */
class ScheduleRepository(context: Context) {
    private val interruptedRunMessage = context.getString(R.string.schedule_run_interrupted)
    private val legacyPreferences = context.getSharedPreferences(LEGACY_PREFS_NAME, Context.MODE_PRIVATE)

    // Never throws: this runs in AndCodeApplication.onCreate, where a Keystore failure would crash
    // the app on every launch. See EncryptedPreferences for how an unusable Keystore is handled.
    private val preferences: SharedPreferences = EncryptedPreferences.open(context, PREFS_NAME)

    // When the Keystore cannot back encrypted storage the preferences above only live in memory, so
    // moving the plaintext legacy copy into them and deleting it would lose the schedules on exit.
    private val keepsLegacyCopy = preferences is InMemorySharedPreferences

    private val mutableSchedules = MutableStateFlow(loadSchedules())
    val schedules: StateFlow<List<Schedule>> = mutableSchedules.asStateFlow()

    private val mutableRuns = MutableStateFlow(loadRuns())
    val runs: StateFlow<List<ScheduleRun>> = mutableRuns.asStateFlow()

    @Synchronized
    fun schedule(id: String): Schedule? = mutableSchedules.value.firstOrNull { it.id == id }

    @Synchronized
    fun upsert(schedule: Schedule) {
        val updatedAt = System.currentTimeMillis()
        val stored = schedule.copy(updatedAt = updatedAt)
        mutableSchedules.update { current ->
            (current.filterNot { it.id == stored.id } + stored)
                .sortedByDescending { it.updatedAt }
        }
        persistSchedules()
    }

    @Synchronized
    fun delete(id: String) {
        mutableSchedules.update { current -> current.filterNot { it.id == id } }
        mutableRuns.update { current -> current.filterNot { it.scheduleId == id } }
        persistSchedules()
        persistRuns()
    }

    /**
     * Deletes every schedule owned by [botId] together with their run history and returns the
     * deleted schedules so the caller can cancel their alarms.
     */
    @Synchronized
    fun deleteForBot(botId: String): List<Schedule> {
        val normalized = botId.trim()
        if (normalized.isEmpty()) return emptyList()
        val removed = mutableSchedules.value.filter { it.botId?.trim() == normalized }
        if (removed.isEmpty()) return emptyList()
        val ids = removed.mapTo(mutableSetOf()) { it.id }
        mutableSchedules.update { current -> current.filterNot { it.id in ids } }
        mutableRuns.update { current -> current.filterNot { it.scheduleId in ids } }
        persistSchedules()
        persistRuns()
        return removed
    }

    @Synchronized
    fun setEnabled(
        id: String,
        enabled: Boolean,
    ) {
        mutableSchedules.update { current ->
            current.map { schedule ->
                if (schedule.id == id) schedule.copy(enabled = enabled, updatedAt = System.currentTimeMillis()) else schedule
            }
        }
        persistSchedules()
    }

    /** Records that a run started and returns the persisted run for later updates. */
    @Synchronized
    fun recordRunStarted(
        schedule: Schedule,
        sessionId: String,
        runtimeId: String,
    ): ScheduleRun {
        val run = ScheduleRun(scheduleId = schedule.id, sessionId = sessionId, runtimeId = runtimeId)
        mutableRuns.update { current -> (listOf(run) + current).take(MAX_RUNS) }
        persistRuns()
        return run
    }

    /** Records a run that was skipped before a session could be created. */
    @Synchronized
    fun recordRunSkipped(
        schedule: Schedule,
        reason: String,
    ): ScheduleRun {
        val run =
            ScheduleRun(
                scheduleId = schedule.id,
                sessionId = "",
                runtimeId = schedule.runtimeId,
                status = ScheduleRunStatus.SKIPPED,
                finishedAt = System.currentTimeMillis(),
                error = reason,
            )
        mutableRuns.update { current -> (listOf(run) + current).take(MAX_RUNS) }
        persistRuns()
        return run
    }

    /**
     * Marks interrupted runs as failed so they cannot block all future executions.
     *
     * Called once as the process comes up, where every run still marked active belongs to a
     * process that is already gone - the executing service dies with it - so none of them is
     * spared. The age cutoff this used to apply kept runs younger than half an hour, and each one
     * it kept went on blocking every later run of its schedule through [hasActiveRun] until it
     * aged out; now that a healthy run may legitimately last hours, waiting that out is no longer
     * an option.
     */
    @Synchronized
    fun reconcileStaleRuns(now: Long = System.currentTimeMillis()): Int {
        val result =
            reconcileStaleScheduleRuns(
                runs = mutableRuns.value,
                now = now,
                interruptedMessage = interruptedRunMessage,
            )
        if (result.reconciled > 0) {
            mutableRuns.value = result.runs
            persistRuns()
        }
        return result.reconciled
    }

    /** Performs a terminal transition only while the run is still active. */
    @Synchronized
    fun finishRun(
        id: String,
        status: ScheduleRunStatus,
        finishedAt: Long = System.currentTimeMillis(),
        error: String? = null,
    ): Boolean {
        if (status == ScheduleRunStatus.PENDING || status == ScheduleRunStatus.RUNNING) return false
        val current = mutableRuns.value.firstOrNull { it.id == id } ?: return false
        if (!current.isActive) return false
        mutableRuns.update { runs ->
            runs.map {
                if (it.id == id) it.copy(status = status, finishedAt = finishedAt, error = error) else it
            }
        }
        persistRuns()
        return true
    }

    /** True while a run for [scheduleId] is still in flight; used to avoid overlapping runs. */
    @Synchronized
    fun hasActiveRun(scheduleId: String): Boolean = mutableRuns.value.any { it.scheduleId == scheduleId && it.isActive }

    private fun loadSchedules(): List<Schedule> {
        val stored = preferences.getString(KEY_SCHEDULES, null)
        if (stored != null) {
            ScheduleCodec.decodeSchedulesOrNull(stored)?.let { return it }
        }
        val legacy = legacyPreferences.getString(KEY_SCHEDULES, null) ?: return emptyList()
        val decoded = ScheduleCodec.decodeSchedulesOrNull(legacy) ?: return emptyList()
        preferences.edit().putString(KEY_SCHEDULES, legacy).apply()
        if (!keepsLegacyCopy) legacyPreferences.edit().remove(KEY_SCHEDULES).apply()
        return decoded
    }

    private fun loadRuns(): List<ScheduleRun> {
        val stored = preferences.getString(KEY_RUNS, null)
        if (stored != null) {
            ScheduleCodec.decodeRunsOrNull(stored)?.let { return it }
        }
        val legacy = legacyPreferences.getString(KEY_RUNS, null) ?: return emptyList()
        val decoded = ScheduleCodec.decodeRunsOrNull(legacy) ?: return emptyList()
        preferences.edit().putString(KEY_RUNS, legacy).apply()
        if (!keepsLegacyCopy) legacyPreferences.edit().remove(KEY_RUNS).apply()
        return decoded
    }

    private fun persistSchedules() {
        preferences.edit().putString(KEY_SCHEDULES, ScheduleCodec.encodeSchedules(mutableSchedules.value)).apply()
    }

    private fun persistRuns() {
        preferences.edit().putString(KEY_RUNS, ScheduleCodec.encodeRuns(mutableRuns.value)).apply()
    }

    private companion object {
        const val PREFS_NAME = "andcode_schedules_secure"
        const val LEGACY_PREFS_NAME = "andcode_schedules"
        const val KEY_SCHEDULES = "schedules"
        const val KEY_RUNS = "runs"
        const val MAX_RUNS = 200
    }
}
