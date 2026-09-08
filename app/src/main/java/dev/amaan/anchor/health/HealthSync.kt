package dev.amaan.anchor.health

import android.content.Context
import android.util.Log
import androidx.core.content.edit
import dev.amaan.anchor.data.AnchorStore
import dev.amaan.anchor.reminder.ReminderScheduler
import dev.amaan.anchor.routine.DayStart
import kotlinx.coroutines.flow.first
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

/** Latest imported session, for the recovery card. */
data class HealthSleepStatus(val sessionStart: Instant, val sessionEnd: Instant, val sleepMinutes: Int, val sourcePackageName: String?)

/**
 * The only source of wake times: the end of the night's sleep from the band. Health Connect is the
 * truth, so a session always overwrites whatever the day held. Reads are throttled by [minGapMinutes]
 * and each read covers only the days since the last one.
 */
object HealthSync {

    const val TAG = "AnchorHealth"
    const val FOREGROUND_GAP_MINUTES = 15L
    const val BACKGROUND_GAP_MINUTES = 6 * 60L
    private val MIN_NIGHT: Duration = Duration.ofHours(3)
    private const val PREFS = "anchor_health"
    private const val KEY_LAST_READ = "last_read_millis"

    suspend fun fill(context: Context, minGapMinutes: Long = BACKGROUND_GAP_MINUTES): HealthSleepStatus? {
        val app = context.applicationContext
        val prefs = app.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val lastRead = prefs.getLong(KEY_LAST_READ, 0L)
        val now = Instant.now()
        if (now.toEpochMilli() - lastRead < minGapMinutes * 60_000L) {
            Log.d(TAG, "skip: read ${(now.toEpochMilli() - lastRead) / 60_000}m ago, gap $minGapMinutes")
            return null
        }

        val source = HealthConnectSleepDataSource(app)
        val availability = source.availability()
        if (availability != HealthConnectAvailability.AVAILABLE) {
            Log.d(TAG, "health connect $availability")
            return null
        }
        val from = if (lastRead == 0L) now.minusSeconds(7 * 24 * 60 * 60) else Instant.ofEpochMilli(lastRead).minusSeconds(36 * 60 * 60)
        val result = source.readSleep(from, now)
        if (result !is HealthConnectSleepRead.Success) {
            Log.d(TAG, "read failed: $result")
            return null
        }
        prefs.edit { putLong(KEY_LAST_READ, now.toEpochMilli()) }
        val sessions = result.sessions
        Log.d(TAG, "read ${sessions.size} sessions since $from: " + sessions.joinToString { "${it.start}→${it.end} ${it.sourcePackageName}" })
        if (sessions.isEmpty()) return null

        val store = AnchorStore(app)
        val zone = ZoneId.systemDefault()
        val paused = store.pausedDays.first()
        val config = store.config.first()
        val plan = store.recoveryPlan.first()
        val todayAnchor = ReminderScheduler.closestAnchorDate(plan?.temporaryWake ?: config.wakeMinutes)

        // The night's sleep is the longest session ending that day; naps are shorter than MIN_NIGHT and ignored.
        sessions.filter { Duration.between(it.start, it.end) >= MIN_NIGHT }
            .groupBy { it.end.atZone(zone).toLocalDate() }
            .mapValues { (_, day) -> day.maxBy { Duration.between(it.start, it.end) } }
            .forEach { (date, session) ->
                if (date in paused || date.isAfter(todayAnchor)) return@forEach
                val end = session.end.atZone(zone)
                Log.d(TAG, "wake $date = ${end.toLocalTime()} from ${session.sourcePackageName}")
                store.logWake(date, end.hour * 60 + end.minute, plan?.temporaryWake ?: config.wakeMinutes)
                if (date == todayAnchor) DayStart.ensureBlock(app)
            }

        val latest = sessions.filter { Duration.between(it.start, it.end) >= MIN_NIGHT }.maxByOrNull { it.end } ?: sessions.maxBy { it.end }
        return HealthSleepStatus(latest.start, latest.end, sleepMinutes(latest), latest.sourcePackageName)
    }

    fun sleepMinutes(session: SleepSession): Int = if (session.stages.isEmpty()) {
        Duration.between(session.start, session.end).toMinutes().toInt()
    } else {
        session.stages
            .filter { it.type in setOf(SleepStageType.SLEEPING, SleepStageType.LIGHT, SleepStageType.DEEP, SleepStageType.REM) }
            .sumOf { Duration.between(it.start, it.end).toMinutes() }.toInt()
    }
}
