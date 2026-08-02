package dev.amaan.anchor.core

import java.time.LocalDate
import java.time.temporal.ChronoUnit
import kotlin.math.abs
import kotlin.math.sign

object AnchorShift {

    const val STEP_MINUTES = 30

    const val WINDOW_DAYS = 7

    const val REQUIRED_HITS = 5

    const val MIN_DAYS_BETWEEN_SHIFTS = 7

    const val GRACE_MINUTES = 30

    data class Progress(
        val hits: Int,
        val required: Int,
        val daysSinceShift: Long,
        val minDaysBetween: Int,
        val atTarget: Boolean,
        val eligible: Boolean,
    ) {
        val stalledOnConsistency: Boolean get() = !atTarget && hits < required
        val waitingToSettle: Boolean get() = !atTarget && hits >= required && daysSinceShift < minDaysBetween
    }

    fun signedDistance(current: Int, target: Int): Int {
        val forwardGap = forward(current, target)
        return if (forwardGap <= MINUTES_PER_DAY - forwardGap) forwardGap
        else forwardGap - MINUTES_PER_DAY
    }

    fun isHit(anchorMinutes: Int, loggedMinutes: Int): Boolean =
        signedDistance(anchorMinutes, loggedMinutes) <= GRACE_MINUTES

    fun hitsInWindow(
        wakeLog: Map<LocalDate, Int>,
        anchorMinutes: Int,
        today: LocalDate,
        pausedDays: Set<LocalDate> = emptySet(),
    ): Int = (1..WINDOW_DAYS)
        .map { today.minusDays(it.toLong()) }
        .filterNot { it in pausedDays }
        .count { date ->
            val logged = wakeLog[date] ?: return@count false
            isHit(anchorMinutes, logged)
        }

    fun progress(
        wakeLog: Map<LocalDate, Int>,
        anchorMinutes: Int,
        targetMinutes: Int,
        today: LocalDate,
        lastShift: LocalDate?,
        pausedDays: Set<LocalDate> = emptySet(),
    ): Progress {
        val atTarget = anchorMinutes == targetMinutes
        val hits = hitsInWindow(wakeLog, anchorMinutes, today, pausedDays)
        val daysSince = lastShift?.let { ChronoUnit.DAYS.between(it, today) }
            ?: MIN_DAYS_BETWEEN_SHIFTS.toLong()
        return Progress(
            hits = hits,
            required = REQUIRED_HITS,
            daysSinceShift = daysSince,
            minDaysBetween = MIN_DAYS_BETWEEN_SHIFTS,
            atTarget = atTarget,
            eligible = !atTarget && hits >= REQUIRED_HITS && daysSince >= MIN_DAYS_BETWEEN_SHIFTS,
        )
    }

    fun advanced(anchorMinutes: Int, targetMinutes: Int, step: Int = STEP_MINUTES): Int {
        val distance = signedDistance(anchorMinutes, targetMinutes)
        if (distance == 0) return anchorMinutes
        val move = minOf(abs(distance), step) * distance.sign
        return wrap(anchorMinutes + move)
    }

    fun nextAnchor(
        wakeLog: Map<LocalDate, Int>,
        anchorMinutes: Int,
        targetMinutes: Int,
        today: LocalDate,
        lastShift: LocalDate?,
        pausedDays: Set<LocalDate> = emptySet(),
        step: Int = STEP_MINUTES,
    ): Int? {
        val p = progress(wakeLog, anchorMinutes, targetMinutes, today, lastShift, pausedDays)
        if (!p.eligible) return null
        return advanced(anchorMinutes, targetMinutes, step)
    }

    fun summary(
        progress: Progress,
        anchorMinutes: Int,
        targetMinutes: Int,
        step: Int = STEP_MINUTES,
    ): String = when {
        progress.atTarget -> "target reached."
        progress.waitingToSettle ->
            "held ${progress.hits}/${WINDOW_DAYS}. next step in " +
                "${progress.minDaysBetween - progress.daysSinceShift} days."
        progress.eligible -> "ready to move to ${formatClock(advanced(anchorMinutes, targetMinutes, step))}."
        else ->
            "held ${progress.hits}/${WINDOW_DAYS} · need ${progress.required} to move " +
                "$step min toward ${formatClock(targetMinutes)}."
    }
}
