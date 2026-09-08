package dev.amaan.anchor.reminder

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import dev.amaan.anchor.core.AnchorConfig
import dev.amaan.anchor.core.wrap
import dev.amaan.anchor.data.RecoveryPlan
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZonedDateTime
import kotlin.math.abs

/** One silent alarm at the wake anchor that starts the day's block. Plus the local-date helpers everything shares. */
object ReminderScheduler {

    const val ACTION_ANCHOR = "dev.amaan.anchor.ANCHOR"
    private const val REQUEST_CODE = 1210

    fun effectiveConfig(config: AnchorConfig, recovery: RecoveryPlan?): AnchorConfig =
        recovery?.let { config.copy(wakeMinutes = it.temporaryWake) } ?: config

    fun schedule(context: Context, config: AnchorConfig) {
        cancelLegacy(context)
        val manager = context.getSystemService(AlarmManager::class.java) ?: return
        set(context, manager, pendingIntent(context, ACTION_ANCHOR, REQUEST_CODE), nextOccurrence(config.wakeMinutes))
    }

    private fun set(context: Context, manager: AlarmManager, pending: PendingIntent, triggerAt: Long) {
        if (exactAllowed(context)) {
            runCatching { manager.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAt, pending) }
                .onFailure { manager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAt, pending) }
        } else {
            manager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAt, pending)
        }
    }

    fun cancel(context: Context) {
        cancelLegacy(context)
        val manager = context.getSystemService(AlarmManager::class.java) ?: return
        manager.cancel(pendingIntent(context, ACTION_ANCHOR, REQUEST_CODE))
    }

    fun exactAllowed(context: Context): Boolean =
        Build.VERSION.SDK_INT < Build.VERSION_CODES.S ||
            context.getSystemService(AlarmManager::class.java)?.canScheduleExactAlarms() == true

    private fun pendingIntent(context: Context, action: String, requestCode: Int): PendingIntent = PendingIntent.getBroadcast(
        context,
        requestCode,
        Intent(context, AnchorReceiver::class.java).setAction(action),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
    )

    /** Alarms from earlier versions, by request code and action, cancelled if they still exist. */
    private fun cancelLegacy(context: Context) {
        val manager = context.getSystemService(AlarmManager::class.java) ?: return
        val legacy = listOf(
            1001 to ("dev.amaan.anchor.alarm.AlarmReceiver" to "dev.amaan.anchor.WAKE"),
            1200 to ("dev.amaan.anchor.reminder.ReminderReceiver" to "dev.amaan.anchor.WIND_DOWN"),
            1201 to ("dev.amaan.anchor.reminder.ReminderReceiver" to "dev.amaan.anchor.OUT_OF_BED_20"),
            1202 to ("dev.amaan.anchor.reminder.ReminderReceiver" to "dev.amaan.anchor.OUT_OF_BED_40"),
            1203 to ("dev.amaan.anchor.reminder.ReminderReceiver" to "dev.amaan.anchor.OUT_OF_BED_60"),
            1210 to ("dev.amaan.anchor.reminder.CheckInReceiver" to "dev.amaan.anchor.CHECK_IN_NUDGE"),
            1211 to ("dev.amaan.anchor.reminder.CheckInReceiver" to "dev.amaan.anchor.CHECK_IN_NUDGE_REPEAT"),
        )
        legacy.forEach { (code, target) ->
            val (className, action) = target
            PendingIntent.getBroadcast(
                context, code,
                Intent().setClassName(context.packageName, className).setAction(action),
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_NO_CREATE,
            )?.let { manager.cancel(it); it.cancel() }
        }
    }

    fun nextOccurrence(minutes: Int): Long = nextOccurrence(minutes, ZonedDateTime.now())

    fun nextOccurrence(minutes: Int, now: LocalDateTime, zone: ZoneId): Long = nextOccurrence(minutes, now.atZone(zone))

    fun nextOccurrence(minutes: Int, now: ZonedDateTime): Long {
        val time = LocalTime.of(wrap(minutes) / 60, wrap(minutes) % 60)
        val today = candidates(now.toLocalDate(), time, now.zone).firstOrNull { it.toInstant().isAfter(now.toInstant()) }
        val next = today ?: candidates(now.toLocalDate().plusDays(1), time, now.zone).first()
        return next.toInstant().toEpochMilli()
    }

    fun nextOccurrenceDate(minutes: Int, now: LocalDateTime = LocalDateTime.now()): LocalDate {
        val time = LocalTime.of(wrap(minutes) / 60, wrap(minutes) % 60)
        val todayAt = LocalDateTime.of(now.toLocalDate(), time)
        return if (todayAt.isAfter(now)) now.toLocalDate() else now.toLocalDate().plusDays(1)
    }

    /** The anchor date whose wake time is nearest to [now]; just after midnight that is yesterday. */
    fun closestAnchorDate(wakeMinutes: Int, now: ZonedDateTime = ZonedDateTime.now()): LocalDate {
        val time = LocalTime.of(wrap(wakeMinutes) / 60, wrap(wakeMinutes) % 60)
        return (-1L..1L)
            .flatMap { delta -> candidates(now.toLocalDate().plusDays(delta), time, now.zone) }
            .minBy { candidate -> abs(candidate.toInstant().toEpochMilli() - now.toInstant().toEpochMilli()) }
            .toLocalDate()
    }

    /** The wall-clock instant of [wakeMinutes] on [date], resolved through daylight-saving gaps. */
    fun occurrenceOn(date: LocalDate, wakeMinutes: Int, zone: ZoneId): ZonedDateTime =
        candidates(date, LocalTime.of(wrap(wakeMinutes) / 60, wrap(wakeMinutes) % 60), zone).first()

    private fun candidates(date: LocalDate, time: LocalTime, zone: ZoneId): List<ZonedDateTime> {
        val local = LocalDateTime.of(date, time)
        val offsets = zone.rules.getValidOffsets(local)
        if (offsets.isEmpty()) {
            val transition = requireNotNull(zone.rules.getTransition(local))
            return listOf(transition.dateTimeAfter.atZone(zone))
        }
        return offsets.map { offset -> ZonedDateTime.ofLocal(local, zone, offset) }.sortedBy(ZonedDateTime::toInstant)
    }
}
