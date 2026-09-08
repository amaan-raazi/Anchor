package dev.amaan.anchor.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import dev.amaan.anchor.core.AnchorConfig
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import java.time.LocalDate

private val Context.dataStore: DataStore<Preferences> by preferencesDataStore(name = "anchor")

data class RecoveryPlan(
    val desiredWake: Int,
    val temporaryWake: Int,
    val stepMinutes: Int,
    val lastEvaluatedDate: LocalDate? = null,
    val lastReason: String? = null,
)

data class Pause(val from: LocalDate, val until: LocalDate) {
    fun covers(date: LocalDate): Boolean = !date.isBefore(from) && !date.isAfter(until)
    fun isOver(today: LocalDate): Boolean = today.isAfter(until)
    fun daysLeft(today: LocalDate): Long =
        java.time.temporal.ChronoUnit.DAYS.between(today, until).coerceAtLeast(0)
}

class AnchorStore(private val context: Context) {

    private object Keys {
        val WAKE = intPreferencesKey("wake_minutes")
        val SLEEP = intPreferencesKey("sleep_minutes")
        val WAKE_LOG = stringSetPreferencesKey("wake_log")
        val WAKE_TARGET_LOG = stringSetPreferencesKey("wake_target_log")

        val RECOVERY_DESIRED = intPreferencesKey("recovery_desired_wake")
        val RECOVERY_TEMPORARY = intPreferencesKey("recovery_temporary_wake")
        val RECOVERY_STEP = intPreferencesKey("recovery_step_minutes")
        val RECOVERY_EVALUATED = stringPreferencesKey("recovery_evaluated_date")
        val RECOVERY_REASON = stringPreferencesKey("recovery_reason")
        val RECOVERY_SNOOZED_UNTIL = stringPreferencesKey("recovery_snoozed_until")
        val RECOVERY_FINISHED = stringPreferencesKey("recovery_finished_date")

        val PAUSED_UNTIL = stringPreferencesKey("paused_until")
        val PAUSED_FROM = stringPreferencesKey("paused_from")
        val PAUSED_DAYS = stringSetPreferencesKey("paused_days")

        /** Keys from removed features; cleared on launch so old installs carry nothing forward. */
        val RETIRED = listOf(
            longPreferencesKey("bed_started_at"), intPreferencesKey("bed_start_minutes"), intPreferencesKey("bed_nudges"),
            stringSetPreferencesKey("bed_log"), booleanPreferencesKey("alarm_enabled"), intPreferencesKey("check_in_minutes"),
            longPreferencesKey("session_last_check"), stringSetPreferencesKey("parked"),
            stringPreferencesKey("session_task"), longPreferencesKey("session_start"),
            intPreferencesKey("target_wake_minutes"), stringPreferencesKey("last_shift"),
            stringSetPreferencesKey("sleep_history"), stringSetPreferencesKey("schedule_history"),
            stringSetPreferencesKey("bedtime_log"), stringSetPreferencesKey("sleep_onset_log"),
            stringPreferencesKey("late_night_date"), stringPreferencesKey("routine_date"),
            longPreferencesKey("routine_block_until"), stringPreferencesKey("routine_laptop"),
            booleanPreferencesKey("routine_laptop_ok"), intPreferencesKey("wind_down_minutes"),
            booleanPreferencesKey("wind_default_30_migrated"), intPreferencesKey("recovery_proposed_wake"),
            intPreferencesKey("recovery_sleep_minutes"), booleanPreferencesKey("recovery_unusually_sleepy"),
            stringPreferencesKey("recovery_evidence_date"), stringPreferencesKey("recovery_proposed_date"),
            stringPreferencesKey("recovery_last_advance_date"),
            stringPreferencesKey("checked_in_date"), stringSetPreferencesKey("health_wake_dates"),
        )
    }

    companion object {
        /** ASCII unit separator; kept as a char code so no editor mangles the escape. */
        val SEP = 31.toChar().toString()
    }

    val config: Flow<AnchorConfig> = context.dataStore.data.map { p ->
        AnchorConfig(
            wakeMinutes = p[Keys.WAKE] ?: AnchorConfig.DEFAULT.wakeMinutes,
            sleepMinutes = p[Keys.SLEEP] ?: AnchorConfig.DEFAULT.sleepMinutes,
        )
    }

    val wakeLog: Flow<Map<LocalDate, Int>> = context.dataStore.data.map { p -> parseDateMap(p[Keys.WAKE_LOG]) }

    val wakeTargetLog: Flow<Map<LocalDate, Int>> = context.dataStore.data.map { p -> parseDateMap(p[Keys.WAKE_TARGET_LOG]) }

    val recoveryPlan: Flow<RecoveryPlan?> = context.dataStore.data.map { p ->
        val desired = p[Keys.RECOVERY_DESIRED] ?: return@map null
        RecoveryPlan(
            desiredWake = desired,
            temporaryWake = p[Keys.RECOVERY_TEMPORARY] ?: desired,
            stepMinutes = p[Keys.RECOVERY_STEP] ?: 30,
            lastEvaluatedDate = p[Keys.RECOVERY_EVALUATED]?.let(::parseDate),
            lastReason = p[Keys.RECOVERY_REASON],
        )
    }

    val recoverySnoozedUntil: Flow<LocalDate?> = context.dataStore.data.map { p -> p[Keys.RECOVERY_SNOOZED_UNTIL]?.let(::parseDate) }

    val recoveryFinishedDate: Flow<LocalDate?> = context.dataStore.data.map { p -> p[Keys.RECOVERY_FINISHED]?.let(::parseDate) }


    val pause: Flow<Pause?> = context.dataStore.data.map { p ->
        val until = p[Keys.PAUSED_UNTIL]?.let(::parseDate) ?: return@map null
        val from = p[Keys.PAUSED_FROM]?.let(::parseDate) ?: until
        Pause(from, until).takeUnless { it.isOver(LocalDate.now()) }
    }

    val pausedDays: Flow<Set<LocalDate>> = context.dataStore.data.map { p ->
        (p[Keys.PAUSED_DAYS] ?: emptySet()).mapNotNullTo(mutableSetOf(), ::parseDate)
    }

    suspend fun setConfig(config: AnchorConfig) {
        context.dataStore.edit { p ->
            p[Keys.WAKE] = config.wakeMinutes
            p[Keys.SLEEP] = config.sleepMinutes
        }
    }

    suspend fun clearRetiredData() {
        context.dataStore.edit { p ->
            Keys.RETIRED.forEach { p.remove(it) }
            // A paused day on or after today while no pause is running is a leftover from a cancelled pause.
            if (p[Keys.PAUSED_UNTIL] == null) {
                val today = LocalDate.now()
                p[Keys.PAUSED_DAYS] = (p[Keys.PAUSED_DAYS] ?: emptySet()).filterTo(mutableSetOf()) { raw -> parseDate(raw)?.isBefore(today) == true }
            }
        }
    }

    suspend fun logWake(date: LocalDate, minutes: Int, targetMinutes: Int) {
        context.dataStore.edit { p ->
            val current = (p[Keys.WAKE_LOG] ?: emptySet()).filterNot { it.startsWith("$date$SEP") }
            p[Keys.WAKE_LOG] = (current.sorted().takeLast(400) + "$date$SEP$minutes").toSet()
            val targets = (p[Keys.WAKE_TARGET_LOG] ?: emptySet()).filterNot { raw -> raw.startsWith("$date$SEP") }
            p[Keys.WAKE_TARGET_LOG] = (targets.sorted().takeLast(400) + "$date$SEP$targetMinutes").toSet()
        }
    }

    suspend fun startRecovery(desiredWake: Int, temporaryWake: Int, stepMinutes: Int, today: LocalDate) {
        context.dataStore.edit { p ->
            p[Keys.RECOVERY_DESIRED] = desiredWake
            p[Keys.RECOVERY_TEMPORARY] = temporaryWake
            p[Keys.RECOVERY_STEP] = stepMinutes
            p[Keys.RECOVERY_EVALUATED] = today.toString()
            p.remove(Keys.RECOVERY_REASON)
            p.remove(Keys.RECOVERY_SNOOZED_UNTIL)
            p.remove(Keys.RECOVERY_FINISHED)
        }
    }

    suspend fun updateRecovery(temporaryWake: Int, evaluated: LocalDate, reason: String) {
        context.dataStore.edit { p ->
            if (p[Keys.RECOVERY_DESIRED] == null) return@edit
            p[Keys.RECOVERY_TEMPORARY] = temporaryWake
            p[Keys.RECOVERY_EVALUATED] = evaluated.toString()
            p[Keys.RECOVERY_REASON] = reason
        }
    }

    suspend fun finishRecovery(date: LocalDate) {
        clearRecovery()
        context.dataStore.edit { p -> p[Keys.RECOVERY_FINISHED] = date.toString() }
    }

    suspend fun snoozeRecovery(until: LocalDate) {
        context.dataStore.edit { p -> p[Keys.RECOVERY_SNOOZED_UNTIL] = until.toString() }
    }

    suspend fun clearRecovery() {
        context.dataStore.edit { p ->
            listOf(Keys.RECOVERY_DESIRED, Keys.RECOVERY_TEMPORARY, Keys.RECOVERY_STEP).forEach { p.remove(it) }
            listOf(Keys.RECOVERY_EVALUATED, Keys.RECOVERY_REASON, Keys.RECOVERY_FINISHED).forEach { p.remove(it) }
        }
    }

    suspend fun pauseUntil(until: LocalDate, from: LocalDate = LocalDate.now()) {
        context.dataStore.edit { p ->
            p[Keys.PAUSED_FROM] = from.toString()
            p[Keys.PAUSED_UNTIL] = until.toString()
            val existing = p[Keys.PAUSED_DAYS] ?: emptySet()
            val added = generateSequence(from) { current -> current.plusDays(1).takeUnless { it.isAfter(until) } }
                .map(LocalDate::toString).toSet()
            p[Keys.PAUSED_DAYS] = (existing + added).sorted().takeLast(800).toSet()
        }
    }

    suspend fun resume() {
        context.dataStore.edit { p ->
            p.remove(Keys.PAUSED_FROM)
            p.remove(Keys.PAUSED_UNTIL)
            // Resuming today means today was not really a pause day either.
            val today = LocalDate.now()
            p[Keys.PAUSED_DAYS] = (p[Keys.PAUSED_DAYS] ?: emptySet())
                .filterTo(mutableSetOf()) { raw -> parseDate(raw)?.isBefore(today) == true }
        }
    }

    private fun parseDate(raw: String): LocalDate? = runCatching { LocalDate.parse(raw) }.getOrNull()

    private fun parseDateMap(raw: Set<String>?): Map<LocalDate, Int> =
        (raw ?: emptySet()).mapNotNull { entry ->
            val parts = entry.split(SEP)
            if (parts.size < 2) return@mapNotNull null
            val date = parseDate(parts[0]) ?: return@mapNotNull null
            date to (parts[1].toIntOrNull() ?: return@mapNotNull null)
        }.toMap()
}
