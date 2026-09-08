package dev.amaan.anchor.core

import java.time.LocalDate

/**
 * Recovery is a ladder of wake times from where you are back to the anchor. The app proposes it
 * after a run of late wakes and, once accepted, climbs it one step per on-time morning.
 */
object RecoveryPolicy {

    /** A wake this far after the anchor counts as a drift day. */
    const val LATE_MINUTES = 60

    /** Consecutive logged drift days before a plan is proposed. */
    const val RUN_DAYS = 3

    /** Days scanned back when looking for the run; unlogged days are skipped, not counted. */
    const val LOOKBACK_DAYS = 14

    /** Sleep this far under the target holds the ladder for a day even after an on-time wake. */
    const val DEBT_MINUTES = 60

    const val SNOOZE_DAYS = 3L

    val STEPS = listOf(15, 30, 60)

    data class Plan(
        val desiredWake: Int,
        val temporaryWake: Int,
        val stepMinutes: Int,
    )

    enum class Outcome(val reason: String) {
        ADVANCE("on time, moved earlier"),
        HOLD_LATE("late, holding"),
        HOLD_DEBT("short sleep, holding"),
        HOLD_UNLOGGED("no wake logged, holding"),
        REBASE("well past the rung, restarting from today's wake"),
        DONE("back on the anchor"),
    }

    data class Evaluation(val temporaryWake: Int, val outcome: Outcome)

    /** True when the most recent [RUN_DAYS] logged, unpaused days all woke at least [LATE_MINUTES] late. */
    fun shouldPropose(
        wakeLog: Map<LocalDate, Int>,
        targetLog: Map<LocalDate, Int>,
        anchorDate: LocalDate,
        pausedDays: Set<LocalDate>,
        defaultTarget: Int,
    ): Boolean {
        var late = 0
        var date = anchorDate
        repeat(LOOKBACK_DAYS) {
            if (date !in pausedDays) {
                val wake = wakeLog[date]
                if (wake != null) {
                    val target = targetLog[date] ?: defaultTarget
                    if (AnchorShift.signedDistance(target, wake) >= LATE_MINUTES) {
                        late++
                        if (late >= RUN_DAYS) return true
                    } else {
                        return false
                    }
                }
            }
            date = date.minusDays(1)
        }
        return false
    }

    fun roundDown15(minutes: Int): Int = wrap(minutes).let { it - it % 15 }

    /** One step from [current] toward [desired], never overshooting. */
    fun stepToward(current: Int, desired: Int, step: Int): Int {
        val distance = AnchorShift.signedDistance(current, desired)
        if (distance == 0) return current
        return wrap(current + minOf(kotlin.math.abs(distance), step) * if (distance > 0) 1 else -1)
    }

    /** Every wake time after [temporary] up to and including [desired]. Empty when already there. */
    fun ladder(temporary: Int, desired: Int, step: Int): List<Int> {
        val out = mutableListOf<Int>()
        var current = temporary
        while (current != desired && out.size < 200) {
            current = stepToward(current, desired, step)
            out += current
        }
        return out
    }

    /**
     * Decide tomorrow's temporary wake from today's evidence. The plan is done only after an
     * on-time morning at the anchor itself, not when the ladder merely reaches it.
     */
    fun evaluate(plan: Plan, todayWake: Int?, sleepMinutes: Int?, sleepTarget: Int): Evaluation {
        if (todayWake == null) return Evaluation(plan.temporaryWake, Outcome.HOLD_UNLOGGED)
        val late = AnchorShift.signedDistance(plan.temporaryWake, todayWake)
        if (late > AnchorShift.GRACE_MINUTES + plan.stepMinutes) return Evaluation(roundDown15(todayWake), Outcome.REBASE)
        if (late > AnchorShift.GRACE_MINUTES) return Evaluation(plan.temporaryWake, Outcome.HOLD_LATE)
        if (plan.temporaryWake == plan.desiredWake) return Evaluation(plan.temporaryWake, Outcome.DONE)
        if (sleepMinutes != null && sleepMinutes < sleepTarget - DEBT_MINUTES) return Evaluation(plan.temporaryWake, Outcome.HOLD_DEBT)
        return Evaluation(stepToward(plan.temporaryWake, plan.desiredWake, plan.stepMinutes), Outcome.ADVANCE)
    }
}
