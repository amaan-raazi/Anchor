package dev.amaan.anchor.reminder

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import dev.amaan.anchor.core.AnchorConfig
import dev.amaan.anchor.core.wrap
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZonedDateTime
import kotlin.math.abs

object ReminderScheduler {

    const val ACTION_WIND_DOWN = "dev.amaan.anchor.WIND_DOWN"
    const val ACTION_OUT_20 = "dev.amaan.anchor.OUT_OF_BED_20"
    const val ACTION_OUT_40 = "dev.amaan.anchor.OUT_OF_BED_40"
    const val ACTION_OUT_60 = "dev.amaan.anchor.OUT_OF_BED_60"
    const val EXTRA_ANCHOR_DATE = "anchor_date"
    const val EXTRA_OFFSET = "offset_minutes"

    private val checks = listOf(
        Check(ACTION_OUT_20, 20, 1201),
        Check(ACTION_OUT_40, 40, 1202),
        Check(ACTION_OUT_60, 60, 1203),
    )

    fun schedule(context: Context, config: AnchorConfig) {
        cancelLegacyAlarm(context)
        scheduleAt(context, ACTION_WIND_DOWN, 1200, config.windStartMinutes)
        checks.forEach { check ->
            val triggerMinutes = wrap(config.wakeMinutes + check.offsetMinutes)
            val triggerAt = nextOccurrence(triggerMinutes)
            val triggerDate = Instant.ofEpochMilli(triggerAt).atZone(ZoneId.systemDefault()).toLocalDate()
            val anchorDate = if (config.wakeMinutes + check.offsetMinutes >= 1440) {
                triggerDate.minusDays(1)
            } else {
                triggerDate
            }
            scheduleAt(
                context = context,
                action = check.action,
                requestCode = check.requestCode,
                minutes = triggerMinutes,
                triggerAt = triggerAt,
                anchorDate = anchorDate,
                offsetMinutes = check.offsetMinutes,
            )
        }
    }

    fun cancel(context: Context) {
        cancelLegacyAlarm(context)
        val manager = context.getSystemService(AlarmManager::class.java)
        listOf(ACTION_WIND_DOWN to 1200).plus(checks.map { it.action to it.requestCode })
            .forEach { (action, requestCode) ->
                manager.cancel(pendingIntent(context, action, requestCode))
            }
    }

    private fun cancelLegacyAlarm(context: Context) {
        val legacy = PendingIntent.getBroadcast(
            context,
            1001,
            Intent()
                .setClassName(context.packageName, "dev.amaan.anchor.alarm.AlarmReceiver")
                .setAction("dev.amaan.anchor.WAKE"),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_NO_CREATE,
        ) ?: return
        context.getSystemService(AlarmManager::class.java).cancel(legacy)
        legacy.cancel()
    }

    private fun scheduleAt(
        context: Context,
        action: String,
        requestCode: Int,
        minutes: Int,
        triggerAt: Long = nextOccurrence(minutes),
        anchorDate: LocalDate? = null,
        offsetMinutes: Int? = null,
    ) {
        val manager = context.getSystemService(AlarmManager::class.java)
        val pending = pendingIntent(context, action, requestCode, anchorDate, offsetMinutes)
        manager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAt, pending)
    }

    private fun pendingIntent(
        context: Context,
        action: String,
        requestCode: Int,
        anchorDate: LocalDate? = null,
        offsetMinutes: Int? = null,
    ): PendingIntent = PendingIntent.getBroadcast(
        context,
        requestCode,
        Intent(context, ReminderReceiver::class.java)
            .setAction(action)
            .apply {
                anchorDate?.let { putExtra(EXTRA_ANCHOR_DATE, it.toString()) }
                offsetMinutes?.let { putExtra(EXTRA_OFFSET, it) }
            },
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
    )

    fun nextOccurrence(minutes: Int): Long = nextOccurrence(minutes, ZonedDateTime.now())

    fun nextOccurrence(minutes: Int, now: LocalDateTime, zone: ZoneId): Long =
        nextOccurrence(minutes, now.atZone(zone))

    fun nextOccurrence(minutes: Int, now: ZonedDateTime): Long {
        val time = LocalTime.of(wrap(minutes) / 60, wrap(minutes) % 60)
        val today = candidates(now.toLocalDate(), time, now.zone)
            .firstOrNull { it.toInstant().isAfter(now.toInstant()) }
        val next = today ?: candidates(now.toLocalDate().plusDays(1), time, now.zone).first()
        return next.toInstant().toEpochMilli()
    }

    fun nextOccurrenceDate(minutes: Int, now: LocalDateTime = LocalDateTime.now()): LocalDate {
        val time = LocalTime.of(wrap(minutes) / 60, wrap(minutes) % 60)
        val todayAt = LocalDateTime.of(now.toLocalDate(), time)
        return if (todayAt.isAfter(now)) now.toLocalDate() else now.toLocalDate().plusDays(1)
    }

    fun closestAnchorDate(wakeMinutes: Int, now: ZonedDateTime = ZonedDateTime.now()): LocalDate {
        val time = LocalTime.of(wrap(wakeMinutes) / 60, wrap(wakeMinutes) % 60)
        return (-1L..1L)
            .flatMap { delta -> candidates(now.toLocalDate().plusDays(delta), time, now.zone) }
            .minBy { candidate -> abs(candidate.toInstant().toEpochMilli() - now.toInstant().toEpochMilli()) }
            .toLocalDate()
    }

    private fun candidates(date: LocalDate, time: LocalTime, zone: ZoneId): List<ZonedDateTime> {
        val local = LocalDateTime.of(date, time)
        val offsets = zone.rules.getValidOffsets(local)
        if (offsets.isEmpty()) {
            val transition = requireNotNull(zone.rules.getTransition(local))
            return listOf(transition.dateTimeAfter.atZone(zone))
        }
        return offsets.map { offset -> ZonedDateTime.ofLocal(local, zone, offset) }
            .sortedBy(ZonedDateTime::toInstant)
    }

    private data class Check(val action: String, val offsetMinutes: Int, val requestCode: Int)
}
