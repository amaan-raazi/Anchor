package dev.amaan.anchor.block

import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.temporal.ChronoUnit

/** A budget is either so many minutes per clock hour, or so many minutes per day. */
enum class BudgetMode { HOURLY, DAILY }

/** What the day start applies: the apps and their budget. */
data class BlockDefaults(
    val packages: Set<String> = emptySet(),
    val mode: BudgetMode = BudgetMode.HOURLY,
    val minutes: Int = 10,
) {
    val isEmpty: Boolean get() = packages.isEmpty()
    val label: String get() = if (mode == BudgetMode.HOURLY) "${minutes}m per hour" else "${minutes}m per day"
}

/** The block in force today, frozen from the defaults when the day starts, ending at the next anchor. */
data class ActiveBlock(
    val date: LocalDate,
    val untilMillis: Long,
    val packages: Set<String>,
    val mode: BudgetMode,
    val minutes: Int,
)

/** Foreground time spent in blocked apps; the day is the active block's date, the hour is a local clock hour. */
data class BudgetUsage(
    val date: LocalDate? = null,
    val dayMillis: Long = 0L,
    val hourKey: Long = 0L,
    val hourMillis: Long = 0L,
)

/** Pure budget arithmetic shared by the blocker, the notification and the home screen. */
object BlockBudget {

    /** Local clock hour, so the reset lands on :00 in every zone, half-hour offsets included. */
    fun hourKey(nowMillis: Long, zone: ZoneId = ZoneId.systemDefault()): Long {
        val local = Instant.ofEpochMilli(nowMillis).atZone(zone)
        return local.toLocalDate().toEpochDay() * 24 + local.hour
    }

    fun isActive(active: ActiveBlock?, nowMillis: Long): Boolean = active != null && nowMillis < active.untilMillis

    fun dayUsed(active: ActiveBlock, usage: BudgetUsage): Long =
        if (usage.date == active.date) usage.dayMillis else 0L

    fun hourUsed(active: ActiveBlock, usage: BudgetUsage, nowMillis: Long, zone: ZoneId = ZoneId.systemDefault()): Long =
        if (usage.date == active.date && usage.hourKey == hourKey(nowMillis, zone)) usage.hourMillis else 0L

    /** Minutes used against the budget that applies. */
    fun used(active: ActiveBlock, usage: BudgetUsage, nowMillis: Long, zone: ZoneId = ZoneId.systemDefault()): Long =
        if (active.mode == BudgetMode.HOURLY) hourUsed(active, usage, nowMillis, zone) else dayUsed(active, usage)

    /**
     * Milliseconds a blocked app may still stay in the foreground right now.
     * null when nothing is blocked, 0 when it must be sent home, otherwise the allowance.
     */
    fun allowanceMillis(active: ActiveBlock?, usage: BudgetUsage, nowMillis: Long, zone: ZoneId = ZoneId.systemDefault()): Long? {
        if (active == null || !isActive(active, nowMillis)) return null
        val left = active.minutes * 60_000L - used(active, usage, nowMillis, zone)
        return minOf(left, active.untilMillis - nowMillis).coerceAtLeast(0L)
    }

    /** Add [elapsedMillis] ending at [nowMillis], resetting the counters when the day or hour changed. */
    fun accumulate(active: ActiveBlock, usage: BudgetUsage, elapsedMillis: Long, nowMillis: Long, zone: ZoneId = ZoneId.systemDefault()): BudgetUsage {
        val hour = hourKey(nowMillis, zone)
        val sameDay = usage.date == active.date
        val sameHour = sameDay && usage.hourKey == hour
        return BudgetUsage(
            date = active.date,
            dayMillis = (if (sameDay) usage.dayMillis else 0L) + elapsedMillis.coerceAtLeast(0L),
            hourKey = hour,
            hourMillis = (if (sameHour) usage.hourMillis else 0L) + elapsedMillis.coerceAtLeast(0L),
        )
    }

    /** When a blocked app can next be opened: the next local hour for an hourly budget, else the end of the block. */
    fun nextAllowanceAt(active: ActiveBlock, nowMillis: Long, zone: ZoneId = ZoneId.systemDefault()): Long {
        if (active.mode == BudgetMode.DAILY) return active.untilMillis
        val nextHour = Instant.ofEpochMilli(nowMillis).atZone(zone).truncatedTo(ChronoUnit.HOURS).plusHours(1)
        return minOf(nextHour.toInstant().toEpochMilli(), active.untilMillis)
    }

    /**
     * One line for the status surfaces: "4/10m this hour" or "31/120m today". When the budget is
     * spent it says so and when it is back: "10/10m this hour · back 15:00". Null when nothing is blocked.
     */
    fun summary(active: ActiveBlock?, usage: BudgetUsage, nowMillis: Long, zone: ZoneId = ZoneId.systemDefault()): String? {
        if (active == null || !isActive(active, nowMillis)) return null
        val used = (used(active, usage, nowMillis, zone) / 60_000).coerceAtMost(active.minutes.toLong())
        val line = "$used/${active.minutes}m " + if (active.mode == BudgetMode.HOURLY) "this hour" else "today"
        if (allowanceMillis(active, usage, nowMillis, zone) != 0L) return line
        val back = Instant.ofEpochMilli(nextAllowanceAt(active, nowMillis, zone)).atZone(zone)
        val tomorrow = back.toLocalDate().isAfter(Instant.ofEpochMilli(nowMillis).atZone(zone).toLocalDate())
        return "$line · back ${"%02d:%02d".format(back.hour, back.minute)}" + if (tomorrow) " tomorrow" else ""
    }
}
