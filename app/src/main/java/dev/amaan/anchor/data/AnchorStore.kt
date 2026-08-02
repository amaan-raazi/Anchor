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

data class FocusSession(
    val task: String,
    val startedAt: Long,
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
        val WIND = intPreferencesKey("wind_down_minutes")
        val SESSION_TASK = stringPreferencesKey("session_task")
        val SESSION_START = longPreferencesKey("session_start")
        val WAKE_LOG = stringSetPreferencesKey("wake_log")

        val PAUSED_UNTIL = stringPreferencesKey("paused_until")
        val PAUSED_FROM = stringPreferencesKey("paused_from")
        val PAUSED_DAYS = stringSetPreferencesKey("paused_days")

        val TARGET_WAKE = intPreferencesKey("target_wake_minutes")
        val LAST_SHIFT = stringPreferencesKey("last_shift")

        val RETIRED_BED_STARTED_AT = longPreferencesKey("bed_started_at")
        val RETIRED_BED_START_MINUTES = intPreferencesKey("bed_start_minutes")
        val RETIRED_BED_NUDGES = intPreferencesKey("bed_nudges")
        val RETIRED_BED_LOG = stringSetPreferencesKey("bed_log")
        val RETIRED_ALARM_ENABLED = booleanPreferencesKey("alarm_enabled")
        val RETIRED_CHECK = intPreferencesKey("check_in_minutes")
        val RETIRED_SESSION_LAST_CHECK = longPreferencesKey("session_last_check")
        val RETIRED_PARKED = stringSetPreferencesKey("parked")
        val WIND_DEFAULT_30_MIGRATED = booleanPreferencesKey("wind_default_30_migrated")
    }

    companion object {
        const val SEP = "\u001F"
    }

    val config: Flow<AnchorConfig> = context.dataStore.data.map { p ->
        AnchorConfig(
            wakeMinutes = p[Keys.WAKE] ?: AnchorConfig.DEFAULT.wakeMinutes,
            sleepMinutes = p[Keys.SLEEP] ?: AnchorConfig.DEFAULT.sleepMinutes,
            windDownMinutes = p[Keys.WIND] ?: AnchorConfig.DEFAULT.windDownMinutes,
        )
    }

    val session: Flow<FocusSession?> = context.dataStore.data.map { p ->
        val task = p[Keys.SESSION_TASK] ?: return@map null
        val start = p[Keys.SESSION_START] ?: return@map null
        FocusSession(
            task = task,
            startedAt = start,
        )
    }

    val wakeLog: Flow<Map<LocalDate, Int>> = context.dataStore.data.map { p ->
        (p[Keys.WAKE_LOG] ?: emptySet()).mapNotNull { raw ->
            val parts = raw.split(SEP)
            if (parts.size < 2) return@mapNotNull null
            val date = runCatching { LocalDate.parse(parts[0]) }.getOrNull() ?: return@mapNotNull null
            val minutes = parts[1].toIntOrNull() ?: return@mapNotNull null
            date to minutes
        }.toMap()
    }

    val pause: Flow<Pause?> = context.dataStore.data.map { p ->
        val until = p[Keys.PAUSED_UNTIL]?.let { runCatching { LocalDate.parse(it) }.getOrNull() }
            ?: return@map null
        val from = p[Keys.PAUSED_FROM]?.let { runCatching { LocalDate.parse(it) }.getOrNull() }
            ?: until
        Pause(from, until).takeUnless { it.isOver(LocalDate.now()) }
    }

    val pausedDays: Flow<Set<LocalDate>> = context.dataStore.data.map { p ->
        (p[Keys.PAUSED_DAYS] ?: emptySet()).mapNotNullTo(mutableSetOf()) { raw ->
            runCatching { LocalDate.parse(raw) }.getOrNull()
        }
    }

    val targetWake: Flow<Int?> = context.dataStore.data.map { it[Keys.TARGET_WAKE] }

    val lastShift: Flow<LocalDate?> = context.dataStore.data.map { p ->
        p[Keys.LAST_SHIFT]?.let { runCatching { LocalDate.parse(it) }.getOrNull() }
    }

    suspend fun setConfig(config: AnchorConfig) {
        context.dataStore.edit { p ->
            p[Keys.WAKE] = config.wakeMinutes
            p[Keys.SLEEP] = config.sleepMinutes
            p[Keys.WIND] = config.windDownMinutes
        }
    }

    suspend fun clearRetiredData() {
        context.dataStore.edit { preferences ->
            preferences.remove(Keys.RETIRED_BED_STARTED_AT)
            preferences.remove(Keys.RETIRED_BED_START_MINUTES)
            preferences.remove(Keys.RETIRED_BED_NUDGES)
            preferences.remove(Keys.RETIRED_BED_LOG)
            preferences.remove(Keys.RETIRED_ALARM_ENABLED)
            preferences.remove(Keys.RETIRED_CHECK)
            preferences.remove(Keys.RETIRED_SESSION_LAST_CHECK)
            preferences.remove(Keys.RETIRED_PARKED)
            if (preferences[Keys.WIND_DEFAULT_30_MIGRATED] != true) {
                if (preferences[Keys.WIND] == 45) preferences[Keys.WIND] = 30
                preferences[Keys.WIND_DEFAULT_30_MIGRATED] = true
            }
        }
    }

    suspend fun startSession(task: String) {
        val now = System.currentTimeMillis()
        context.dataStore.edit { p ->
            p[Keys.SESSION_TASK] = task
            p[Keys.SESSION_START] = now
        }
    }

    suspend fun endSession() {
        context.dataStore.edit { p ->
            p.remove(Keys.SESSION_TASK)
            p.remove(Keys.SESSION_START)
            p.remove(Keys.RETIRED_SESSION_LAST_CHECK)
        }
    }

    suspend fun logWake(date: LocalDate, minutes: Int) {
        context.dataStore.edit { p ->
            val current = (p[Keys.WAKE_LOG] ?: emptySet()).filterNot { it.startsWith("$date$SEP") }
            val trimmed = current.sorted().takeLast(400)
            p[Keys.WAKE_LOG] = (trimmed + "$date$SEP$minutes").toSet()
        }
    }

    suspend fun setTargetWake(minutes: Int?) {
        context.dataStore.edit { p ->
            if (minutes == null) p.remove(Keys.TARGET_WAKE) else p[Keys.TARGET_WAKE] = minutes
        }
    }

    suspend fun applyShift(newWakeMinutes: Int, on: LocalDate = LocalDate.now()) {
        context.dataStore.edit { p ->
            p[Keys.WAKE] = newWakeMinutes
            p[Keys.LAST_SHIFT] = on.toString()
        }
    }

    suspend fun pauseUntil(until: LocalDate, from: LocalDate = LocalDate.now()) {
        context.dataStore.edit { p ->
            p[Keys.PAUSED_FROM] = from.toString()
            p[Keys.PAUSED_UNTIL] = until.toString()
            val existing = p[Keys.PAUSED_DAYS] ?: emptySet()
            val added = generateSequence(from) { current ->
                current.plusDays(1).takeUnless { it.isAfter(until) }
            }.map(LocalDate::toString).toSet()
            p[Keys.PAUSED_DAYS] = (existing + added)
                .sorted()
                .takeLast(800)
                .toSet()
        }
    }

    suspend fun resume() {
        context.dataStore.edit { p ->
            p.remove(Keys.PAUSED_FROM)
            p.remove(Keys.PAUSED_UNTIL)
            val today = LocalDate.now()
            p[Keys.PAUSED_DAYS] = (p[Keys.PAUSED_DAYS] ?: emptySet())
                .filterTo(mutableSetOf()) { raw ->
                    runCatching { LocalDate.parse(raw) }.getOrNull()?.isAfter(today) == false
                }
        }
    }

}
