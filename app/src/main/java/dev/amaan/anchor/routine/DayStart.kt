package dev.amaan.anchor.routine

import android.content.Context
import dev.amaan.anchor.block.BlockStore
import dev.amaan.anchor.data.AnchorStore
import dev.amaan.anchor.reminder.ReminderScheduler
import kotlinx.coroutines.flow.first

/** Starts today's block if it has not started yet. Called at the anchor alarm and when the band reports a wake. */
object DayStart {

    suspend fun ensureBlock(context: Context): Boolean {
        val app = context.applicationContext
        val store = AnchorStore(app)
        val blocks = BlockStore(app)
        val config = ReminderScheduler.effectiveConfig(store.config.first(), store.recoveryPlan.first())
        val anchorDate = ReminderScheduler.closestAnchorDate(config.wakeMinutes)
        val current = blocks.active.first()
        if (current != null && current.date == anchorDate) return false
        if (blocks.defaults.first().isEmpty) return false
        return blocks.start(anchorDate, ReminderScheduler.nextOccurrence(config.wakeMinutes))
    }
}
