package dev.amaan.anchor.routine

import android.content.Context
import dev.amaan.anchor.core.RecoveryPolicy
import dev.amaan.anchor.data.AnchorStore
import dev.amaan.anchor.reminder.ReminderScheduler
import kotlinx.coroutines.flow.first
import java.time.ZonedDateTime

/** Climbs the recovery ladder once per anchor day, from whatever wake evidence exists. */
object RecoveryEngine {

    /** Hours after the temporary wake before an unlogged day is judged. */
    private const val JUDGE_AFTER_HOURS = 6L

    suspend fun evaluate(context: Context, sleepMinutes: Int? = null) {
        val store = AnchorStore(context.applicationContext)
        val plan = store.recoveryPlan.first() ?: return
        if (store.pause.first() != null) return
        val now = ZonedDateTime.now()
        val today = ReminderScheduler.closestAnchorDate(plan.temporaryWake, now)
        if (plan.lastEvaluatedDate == today) return
        val wake = store.wakeLog.first()[today]
        if (wake == null) {
            val anchorAt = ReminderScheduler.occurrenceOn(today, plan.temporaryWake, now.zone)
            if (now.isBefore(anchorAt.plusHours(JUDGE_AFTER_HOURS))) return
        }
        val result = RecoveryPolicy.evaluate(
            RecoveryPolicy.Plan(plan.desiredWake, plan.temporaryWake, plan.stepMinutes),
            wake,
            sleepMinutes,
            store.config.first().sleepMinutes,
        )
        if (result.outcome == RecoveryPolicy.Outcome.DONE) {
            store.finishRecovery(today)
            ReminderScheduler.schedule(context, store.config.first())
        } else {
            store.updateRecovery(result.temporaryWake, today, result.outcome.reason)
            ReminderScheduler.schedule(context, store.config.first().copy(wakeMinutes = result.temporaryWake))
        }
    }
}
