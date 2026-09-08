package dev.amaan.anchor.reminder

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import dev.amaan.anchor.AnchorApp
import dev.amaan.anchor.data.AnchorStore
import dev.amaan.anchor.notify.StatusNotifier
import dev.amaan.anchor.routine.DayStart
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

/** Fires at the wake anchor: starts today's block, then arms tomorrow's alarm. Nothing is shown. */
class AnchorReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != ReminderScheduler.ACTION_ANCHOR) return
        val pending = goAsync()
        val app = context.applicationContext
        AnchorApp.scope.launch {
            try {
                val store = AnchorStore(app)
                if (store.pause.first() != null) return@launch
                DayStart.ensureBlock(app)
                ReminderScheduler.schedule(app, ReminderScheduler.effectiveConfig(store.config.first(), store.recoveryPlan.first()))
                StatusNotifier.refreshNow(app)
            } finally {
                pending.finish()
            }
        }
    }
}
